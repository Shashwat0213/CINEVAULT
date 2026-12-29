package com.cinevault.app.web

import android.webkit.JavascriptInterface
import com.cinevault.app.BuildConfig

class CineVaultJsBridge(
    private val onStartGoogleSignIn: () -> Unit,
    private val onOpenAndroidSettings: () -> Unit,
    private val onCheckForUpdates: () -> Unit,
    private val onSyncTheme: (bgHex: String, isLight: Boolean) -> Unit,
    private val onShareText: (title: String, text: String) -> Unit,
    private val onExportJson: (filename: String, content: String) -> Unit,
    private val onShowNotification: (title: String, body: String, channelId: String) -> Unit,
    private val onHaptic: () -> Unit,
    private val onReloadApp: () -> Unit,
    private val onBackExhausted: (closedModal: Boolean) -> Unit
) {
    @JavascriptInterface
    fun startGoogleSignIn() = onStartGoogleSignIn()

    @JavascriptInterface
    fun openAndroidSettings() = onOpenAndroidSettings()

    @JavascriptInterface
    fun checkForUpdates() = onCheckForUpdates()

    @JavascriptInterface
    fun syncTheme(bgHex: String, isLight: Boolean) = onSyncTheme(bgHex, isLight)

    @JavascriptInterface
    fun shareText(title: String, text: String) = onShareText(title, text)

    @JavascriptInterface
    fun exportJson(filename: String, content: String) = onExportJson(filename, content)

    @JavascriptInterface
    fun showNotification(title: String, body: String, channelId: String) =
        onShowNotification(title, body, channelId)

    @JavascriptInterface
    fun haptic() = onHaptic()

    @JavascriptInterface
    fun reloadApp() = onReloadApp()

    @JavascriptInterface
    fun getAppVersion(): String = BuildConfig.VERSION_NAME

    @JavascriptInterface
    fun onBackResult(closedModal: Boolean) = onBackExhausted(closedModal)

    companion object {
        const val BRIDGE_NAME = "AndroidNative"

        /**
         * Injected into the live CineVault website when running inside the Android app.
         * Leaves the website's layout, animations, and visuals 100% identical while wiring
         * Google Sign-In, native Share, JSON backup export, status bar theme matching,
         * and subtle native app entries inside the existing ⋯ Tools Menu.
         */
        fun buildInjectScript(): String = """
            (function () {
              if (!window.AndroidNative) return;
              if (window.__CV_ANDROID_BRIDGE_READY__) {
                if (typeof window.__CV_SYNC_THEME__ === 'function') window.__CV_SYNC_THEME__();
                return;
              }
              window.__CV_ANDROID_BRIDGE_READY__ = true;

              // 1. Sync Android status/nav bar with the active CineVault theme
              function syncThemeToAndroid() {
                try {
                  var cs = getComputedStyle(document.body);
                  var bg = (cs.getPropertyValue('--bg') || '#08060f').trim();
                  if (!bg || bg.charAt(0) !== '#') {
                    bg = cs.backgroundColor || '#08060f';
                  }
                  var isLight = document.body.classList.contains('light');
                  window.AndroidNative.syncTheme(bg, isLight);
                } catch (e) {}
              }
              window.__CV_SYNC_THEME__ = syncThemeToAndroid;
              syncThemeToAndroid();

              try {
                new MutationObserver(function () {
                  setTimeout(syncThemeToAndroid, 60);
                }).observe(document.body, {
                  attributes: true,
                  attributeFilter: ['class', 'data-accent', 'data-theme', 'style']
                });
              } catch (e) {}

              // 2. Intercept Google Sign-In button -> open phone's real browser auth bridge
              document.addEventListener('click', function (e) {
                var btn = e.target && e.target.closest ? e.target.closest('#gatewayGoogleBtn') : null;
                if (!btn) return;
                e.preventDefault();
                e.stopPropagation();
                e.stopImmediatePropagation();
                try {
                  if (window.CV_AUTH && window.CV_AUTH.setGatewayMessage) {
                    window.CV_AUTH.setGatewayMessage('Opening Google Sign-In in your browser...', false);
                  }
                } catch (_) {}
                window.AndroidNative.startGoogleSignIn();
              }, true);

              // 3. Receive Google OAuth credential returned from auth-bridge.html
              window.__CV_COMPLETE_GOOGLE_SIGNIN__ = async function (idToken, accessToken) {
                try {
                  var tries = 0;
                  while ((!window.CV || !window.CV.firebaseAuth || !window.CV.firebaseModules) && tries < 30) {
                    await new Promise(function (r) { setTimeout(r, 200); });
                    tries++;
                  }
                  if (!window.CV || !window.CV.firebaseAuth || !window.CV.firebaseModules) {
                    throw new Error('Firebase Auth is still loading. Please try again.');
                  }
                  var authMod = window.CV.firebaseModules.authMod;
                  var dbMod = window.CV.firebaseModules.dbMod;
                  var cred = authMod.GoogleAuthProvider.credential(idToken || null, accessToken || null);
                  var result = await authMod.signInWithCredential(window.CV.firebaseAuth, cred);
                  var user = result.user;
                  if (window.CV.firebaseDb && dbMod && user) {
                    await dbMod.setDoc(
                      dbMod.doc(window.CV.firebaseDb, 'users', user.uid),
                      {
                        uid: user.uid,
                        email: user.email || '',
                        displayName: user.displayName || '',
                        photoURL: user.photoURL || '',
                        role: 'user',
                        updatedAt: dbMod.serverTimestamp()
                      },
                      { merge: true }
                    ).catch(function () {});
                  }
                  if (window.CV_AUTH && window.CV_AUTH.closeAuth) window.CV_AUTH.closeAuth();
                  if (window.CV_APP && window.CV_APP.toast) window.CV_APP.toast('✓ Signed in with Google!');
                } catch (err) {
                  var msg = (err && err.message ? err.message : 'Google Sign-In failed').replace('Firebase: ', '');
                  if (window.CV_AUTH && window.CV_AUTH.setGatewayMessage) {
                    window.CV_AUTH.setGatewayMessage(msg, true);
                  }
                  if (window.CV_APP && window.CV_APP.toast) window.CV_APP.toast('❌ ' + msg, true);
                }
              };

              // 4. Native Android Share Sheet polyfill for navigator.share
              navigator.share = function (data) {
                return new Promise(function (resolve) {
                  var title = (data && data.title) ? String(data.title) : 'CineVault';
                  var parts = [];
                  if (data && data.text) parts.push(String(data.text));
                  if (data && data.url) parts.push(String(data.url));
                  window.AndroidNative.shareText(title, parts.join('\n'));
                  resolve();
                });
              };

              // 5. Intercept JSON backup Blob downloads so Export Backup works cleanly on Android
              if (!window.__CV_ORIG_CREATE_OBJECT_URL__ && URL.createObjectURL) {
                window.__CV_BLOB_MAP__ = {};
                window.__CV_ORIG_CREATE_OBJECT_URL__ = URL.createObjectURL.bind(URL);
                URL.createObjectURL = function (blob) {
                  var url = window.__CV_ORIG_CREATE_OBJECT_URL__(blob);
                  try {
                    if (blob && blob.type && blob.type.indexOf('json') !== -1) {
                      window.__CV_BLOB_MAP__[url] = blob;
                      setTimeout(function () { delete window.__CV_BLOB_MAP__[url]; }, 15000);
                    }
                  } catch (e) {}
                  return url;
                };
                var origClick = HTMLAnchorElement.prototype.click;
                HTMLAnchorElement.prototype.click = function () {
                  try {
                    if (this.download && this.href && window.__CV_BLOB_MAP__[this.href]) {
                      var b = window.__CV_BLOB_MAP__[this.href];
                      var name = this.download || ('cinevault-backup-' + Date.now() + '.json');
                      var reader = new FileReader();
                      reader.onload = function () {
                        window.AndroidNative.exportJson(name, String(reader.result || ''));
                      };
                      reader.readAsText(b);
                      return;
                    }
                  } catch (e) {}
                  return origClick.apply(this, arguments);
                };
              }

              // 6. Add clean native entries inside the website's own ⋯ Tools Menu (exact same look!)
              function injectToolsMenuItems() {
                var menu = document.getElementById('headerToolsMenu');
                if (!menu || document.getElementById('androidSettingsMenuBtn')) return;
                var divider = document.createElement('div');
                divider.className = 'tools-divider';
                menu.appendChild(divider);

                var ver = '';
                try { ver = window.AndroidNative.getAppVersion() || ''; } catch (e) {}

                var updateBtn = document.createElement('button');
                updateBtn.className = 'tools-item';
                updateBtn.id = 'androidUpdateMenuBtn';
                updateBtn.setAttribute('role', 'menuitem');
                updateBtn.textContent = '🔄 App Update' + (ver ? ' (v' + ver + ')' : '');
                updateBtn.addEventListener('click', function () {
                  menu.classList.remove('open');
                  window.AndroidNative.checkForUpdates();
                });
                menu.appendChild(updateBtn);

                var settingsBtn = document.createElement('button');
                settingsBtn.className = 'tools-item';
                settingsBtn.id = 'androidSettingsMenuBtn';
                settingsBtn.setAttribute('role', 'menuitem');
                settingsBtn.textContent = '⚙️ Android Settings';
                settingsBtn.addEventListener('click', function () {
                  menu.classList.remove('open');
                  window.AndroidNative.openAndroidSettings();
                });
                menu.appendChild(settingsBtn);
              }
              injectToolsMenuItems();
              setTimeout(injectToolsMenuItems, 1200);

              // 7. Hardware back button helper: close any open CineVault modal first
              window.__CV_HANDLE_BACK__ = function () {
                var closed = false;
                var gw = document.getElementById('authGatewayModal');
                if (gw && gw.classList.contains('open')) {
                  gw.classList.remove('open');
                  closed = true;
                } else {
                  var tools = document.getElementById('headerToolsMenu');
                  if (tools && tools.classList.contains('open')) {
                    tools.classList.remove('open');
                    closed = true;
                  } else {
                    var openModals = document.querySelectorAll('.modal.open');
                    if (openModals && openModals.length > 0) {
                      var last = openModals[openModals.length - 1];
                      var closeBtn = last.querySelector('.modal-close');
                      if (closeBtn) closeBtn.click();
                      else last.classList.remove('open');
                      closed = true;
                    }
                  }
                }
                window.AndroidNative.onBackResult(closed);
              };

              // 8. Native notification trigger when achievements unlock
              try {
                if (window.CV_APP && typeof window.CV_APP.toast === 'function' && !window.__CV_TOAST_HOOKED__) {
                  window.__CV_TOAST_HOOKED__ = true;
                  var origToast = window.CV_APP.toast.bind(window.CV_APP);
                  window.CV_APP.toast = function (msg, isErr) {
                    var str = String(msg || '');
                    if (!isErr && (str.indexOf('Achievement unlocked') !== -1 || str.indexOf('Badge') !== -1)) {
                      window.AndroidNative.showNotification('🏆 CineVault Achievement', str, 'cinevault_achievements');
                    }
                    return origToast(msg, isErr);
                  };
                }
              } catch (e) {}

              // 9. Prevent accidental zoom quirks + smooth touch feedback on primary actions
              try {
                document.body.style.webkitTapHighlightColor = 'transparent';
              } catch (e) {}
            })();
        """.trimIndent()
    }
}
