/* =========================================================
   CINEVAULT — AUTH MODULE
   Firebase Authentication + Cloud Sync
========================================================= */

(function () {
  "use strict";

  const CFG = window.CV_CONFIG;
  const state = window.CV;

  if (!CFG || !state) {
    console.error("❌ config.js not loaded before auth.js");
    return;
  }

  const $ = function (id) { return document.getElementById(id); };

  /* ============ HELPERS ============ */
  function setCloudStatus(text, statusType) {
    const el = $("cloudStatus");
    if (!el) return;
    el.textContent = text;
    el.classList.add("on");
    if (statusType === "ok") el.style.color = "#22c55e";
    else if (statusType === "error") el.style.color = "#ff7b7b";
    else el.style.color = "#ffffff";
  }

  let firebaseInitialized = false;
  let uiBound = false;

  function safeHttpUrl(url) {
    if (!url) return "";
    try {
      const parsed = new URL(url, window.location.origin);
      return (parsed.protocol === "https:" || parsed.protocol === "http:") ? parsed.href : "";
    } catch (e) {
      return "";
    }
  }

  function getLocalUpdatedAt() {
    try {
      return parseInt(localStorage.getItem(CFG.STORAGE_KEYS.VAULT_UPDATED_AT) || "0", 10) || 0;
    } catch (e) {
      return 0;
    }
  }

  function setLocalUpdatedAt(ts) {
    try {
      localStorage.setItem(CFG.STORAGE_KEYS.VAULT_UPDATED_AT, String(ts || Date.now()));
    } catch (e) { /* ignore */ }
  }

  function clearLocalUserData() {
    state.vault = [];
    state.collections = [];
    state.achievements = {};
    state.watchHistory = {};
    saveLocal(0);
    try {
      localStorage.removeItem(CFG.STORAGE_KEYS.COLLECTIONS);
      localStorage.removeItem(CFG.STORAGE_KEYS.ACHIEVEMENTS);
      localStorage.removeItem(CFG.STORAGE_KEYS.WATCH_HISTORY);
    } catch (e) { /* ignore */ }
    if (window.CV_ADVANCED && window.CV_ADVANCED.setGoals) {
      window.CV_ADVANCED.setGoals([], true);
    }
    if (window.CV_APP && window.CV_APP.renderAll) {
      window.CV_APP.renderAll();
    }
  }

  function setGatewayMessage(msg, isError) {
    const el = $("gatewayMsg");
    if (!el) return;
    if (!msg) {
      el.textContent = "";
      el.style.display = "none";
      return;
    }
    el.textContent = msg;
    el.style.display = "block";
    el.classList.toggle("err", !!isError);
    el.classList.toggle("ok", !isError);
  }

  function closeGatewayModal() {
    const modal = $("authGatewayModal");
    if (modal) modal.classList.remove("open");
    setGatewayMessage("");
  }

  /* =========================================================
     INIT FIREBASE
  ========================================================= */
  async function initFirebase() {
    if (firebaseInitialized) return;
    firebaseInitialized = true;

    if (!CFG.FIREBASE_READY) {
      console.warn("⚠️ Firebase not configured — running in local mode");
      setCloudStatus("☁ Local mode");
      return;
    }

    try {
      const appMod = await import("https://www.gstatic.com/firebasejs/10.14.1/firebase-app.js");
      const authMod = await import("https://www.gstatic.com/firebasejs/10.14.1/firebase-auth.js");
      const dbMod = await import("https://www.gstatic.com/firebasejs/10.14.1/firebase-firestore.js");

      const app = appMod.getApps && appMod.getApps().length > 0
        ? appMod.getApps()[0]
        : appMod.initializeApp(CFG.FIREBASE_CONFIG);
      state.firebaseAuth = authMod.getAuth(app);
      state.firebaseDb = dbMod.getFirestore(app);
      state.firebaseModules = { appMod, authMod, dbMod };

      // Keep session persistent
      try {
        await authMod.setPersistence(state.firebaseAuth, authMod.browserLocalPersistence);
      } catch (e) { /* ignore */ }

      // Auth state listener
      authMod.onAuthStateChanged(state.firebaseAuth, async function (user) {
        state.currentUser = user;
        window.CV_USER = user; // Global check for silent button
        await handleAuthState(user);
        window.dispatchEvent(new Event("authStateChanged")); // Notify UI
      });

      console.log("🔥 Firebase initialized");
      setCloudStatus("☁ Cloud ready", "ok");
    } catch (err) {
      firebaseInitialized = false;
      console.error("Firebase init failed:", err);
      setCloudStatus("☁ Cloud off — using local", "error");
    }
  }

  /* =========================================================
     HANDLE AUTH STATE
  ========================================================= */
  async function handleAuthState(user) {
    const userBox = $("authUserBox");

    if (user) {
      const name = user.displayName || (user.email || "User").split("@")[0];

      // Prevent leaking a previous account's local vault into a newly signed-in account
      try {
        const lastUid = localStorage.getItem(CFG.STORAGE_KEYS.LAST_UID);
        if (lastUid && lastUid !== user.uid) {
          clearLocalUserData();
        }
        localStorage.setItem(CFG.STORAGE_KEYS.LAST_UID, user.uid);
      } catch (e) { /* ignore */ }

      if (userBox) {
        userBox.classList.add("on");
        userBox.style.display = "flex";
      }

      const nameEl = $("authUserName");
      const avatar = $("authAvatar");
      const status = $("authStatus");

      if (nameEl) nameEl.textContent = name;
      if (status) {
        status.textContent = "☁ Synced";
        status.classList.add("ok");
      }

      if (avatar) {
        avatar.textContent = "";
        const safePhoto = safeHttpUrl(user.photoURL);
        if (safePhoto) {
          const img = document.createElement("img");
          img.src = safePhoto;
          img.alt = name;
          img.style.width = "100%";
          img.style.height = "100%";
          img.style.borderRadius = "50%";
          img.style.objectFit = "cover";
          img.referrerPolicy = "no-referrer";
          avatar.appendChild(img);
        } else {
          avatar.textContent = name.charAt(0).toUpperCase();
        }
      }

      // Load vault from cloud
      setCloudStatus("☁ Loading vault…");
      await loadCloudVault();
      setCloudStatus("☁ Synced", "ok");
    } else {
      if (userBox) {
        userBox.classList.remove("on");
        userBox.style.display = "none";
      }

      const status = $("authStatus");
      if (status) {
        status.textContent = "Local";
        status.classList.remove("ok");
      }

      setCloudStatus("☁ Local mode");
    }
  }

  /* =========================================================
     LOAD VAULT FROM CLOUD (timestamp-based sync)
  ========================================================= */
  async function loadCloudVault() {
    if (!state.currentUser || !state.firebaseDb || !state.firebaseModules) return;

    try {
      const { dbMod } = state.firebaseModules;
      const ref = dbMod.doc(state.firebaseDb, "users", state.currentUser.uid, "data", "vault");
      const snap = await dbMod.getDoc(ref);

      if (snap.exists()) {
        const data = snap.data();
        const cloudUpdatedAt = typeof data.clientUpdatedAt === "number"
          ? data.clientUpdatedAt
          : (data.updatedAt && typeof data.updatedAt.toMillis === "function" ? data.updatedAt.toMillis() : 0);
        const localUpdatedAt = getLocalUpdatedAt();
        const hasCloudData =
          (Array.isArray(data.movies) && data.movies.length > 0) ||
          (Array.isArray(data.collections) && data.collections.length > 0) ||
          (Array.isArray(data.goals) && data.goals.length > 0);

        if (hasCloudData && (cloudUpdatedAt >= localUpdatedAt || state.vault.length === 0)) {
          if (Array.isArray(data.movies)) state.vault = data.movies;
          if (Array.isArray(data.collections)) state.collections = data.collections;
          if (data.achievements && typeof data.achievements === "object") state.achievements = data.achievements;
          if (data.watchHistory && typeof data.watchHistory === "object") state.watchHistory = data.watchHistory;
          if (Array.isArray(data.goals) && window.CV_ADVANCED && window.CV_ADVANCED.setGoals) {
            window.CV_ADVANCED.setGoals(data.goals, true);
          }

          saveLocal(cloudUpdatedAt || Date.now());
          try {
            localStorage.setItem(CFG.STORAGE_KEYS.COLLECTIONS, JSON.stringify(state.collections));
            localStorage.setItem(CFG.STORAGE_KEYS.ACHIEVEMENTS, JSON.stringify(state.achievements));
            localStorage.setItem(CFG.STORAGE_KEYS.WATCH_HISTORY, JSON.stringify(state.watchHistory));
          } catch (e) { /* ignore */ }

          if (window.CV_APP && window.CV_APP.renderAll) window.CV_APP.renderAll();
          if (window.CV_APP && window.CV_APP.toast) window.CV_APP.toast("✓ Vault synced from cloud");
        } else {
          await saveCloudVault();
        }
      } else {
        await saveCloudVault();
      }
    } catch (err) {
      console.error("Cloud load failed:", err);
      setCloudStatus("☁ Load failed", "error");
    }
  }

  /* =========================================================
     SAVE VAULT TO CLOUD
  ========================================================= */
  async function saveCloudVault() {
    if (!state.currentUser || !state.firebaseDb || !state.firebaseModules) return;

    try {
      const { dbMod } = state.firebaseModules;
      const ref = dbMod.doc(state.firebaseDb, "users", state.currentUser.uid, "data", "vault");
      const now = Date.now();
      const goals = (window.CV_ADVANCED && window.CV_ADVANCED.getGoals)
        ? window.CV_ADVANCED.getGoals()
        : [];

      await dbMod.setDoc(ref, {
        movies: state.vault,
        collections: state.collections,
        achievements: state.achievements,
        watchHistory: state.watchHistory,
        goals: goals,
        clientUpdatedAt: now,
        updatedAt: dbMod.serverTimestamp()
      }, { merge: true });

      setLocalUpdatedAt(now);
      setCloudStatus("☁ Synced", "ok");
    } catch (err) {
      console.error("Cloud save failed:", err);
      setCloudStatus("☁ Save failed", "error");
    }
  }

  function scheduleCloudSave() {
    setLocalUpdatedAt(Date.now());
    if (!state.currentUser) return;
    clearTimeout(state.cloudSaveTimer);
    state.cloudSaveTimer = setTimeout(saveCloudVault, CFG.APP_CONFIG.cloudSaveDebounce);
  }

  function saveLocal(timestamp) {
    try {
      localStorage.setItem(CFG.STORAGE_KEYS.VAULT, JSON.stringify(state.vault));
      setLocalUpdatedAt(timestamp != null ? timestamp : Date.now());
    } catch (e) { /* ignore */ }
  }

  /* =========================================================
     EMAIL / PASSWORD SUBMIT (GATEWAY FORM)
  ========================================================= */
  async function handleGatewayAuth(isLoginMode) {
    if (!state.firebaseAuth) {
      const msg = "Auth system loading. Please wait...";
      setGatewayMessage(msg, true);
      if (window.CV_APP) window.CV_APP.toast(msg, true);
      return;
    }

    const email = $("gatewayEmail") ? $("gatewayEmail").value.trim() : "";
    const password = $("gatewayPassword") ? $("gatewayPassword").value : "";
    const name = $("gatewayName") ? $("gatewayName").value.trim() : "";

    if (!email || !password) {
      const msg = "Please enter email and password.";
      setGatewayMessage(msg, true);
      if (window.CV_APP) window.CV_APP.toast(msg, true);
      return;
    }

    setGatewayMessage("");
    const submitBtn = $("gatewaySubmitBtn");
    if (submitBtn) {
      submitBtn.disabled = true;
      submitBtn.textContent = "Please wait...";
    }

    try {
      const { authMod, dbMod } = state.firebaseModules;

      if (isLoginMode) {
        await authMod.signInWithEmailAndPassword(state.firebaseAuth, email, password);
        if (window.CV_APP) window.CV_APP.toast("✓ Logged in!");
      } else {
        const cred = await authMod.createUserWithEmailAndPassword(state.firebaseAuth, email, password);
        if (name) await authMod.updateProfile(cred.user, { displayName: name });

        await dbMod.setDoc(
          dbMod.doc(state.firebaseDb, "users", cred.user.uid),
          {
            uid: cred.user.uid,
            email: email,
            displayName: name || email.split("@")[0],
            role: "user",
            createdAt: dbMod.serverTimestamp()
          },
          { merge: true }
        );
        if (window.CV_APP) window.CV_APP.toast("✓ Account created!");
      }

      closeGatewayModal();
    } catch (err) {
      const msgs = {
        "auth/invalid-credential": "Email or password is incorrect.",
        "auth/email-already-in-use": "Email already registered. Try login.",
        "auth/weak-password": "Password must be at least 6 characters.",
        "auth/invalid-email": "Please enter a valid email.",
        "auth/too-many-requests": "Too many attempts. Please try again later."
      };
      const text = msgs[err.code] || err.message.replace("Firebase: ", "");
      setGatewayMessage(text, true);
      if (window.CV_APP) window.CV_APP.toast(text, true);
    } finally {
      if (submitBtn) {
        submitBtn.disabled = false;
        submitBtn.textContent = submitBtn.dataset.mode === "login" ? "Login" : "Sign Up";
      }
    }
  }

  /* =========================================================
     FORGOT PASSWORD
  ========================================================= */
  async function handleForgotPassword() {
    if (!state.firebaseAuth || !state.firebaseModules) {
      setGatewayMessage("Auth system loading. Please wait...", true);
      return;
    }

    const email = $("gatewayEmail") ? $("gatewayEmail").value.trim() : "";
    if (!email) {
      setGatewayMessage("Enter your email address above first.", true);
      if ($("gatewayEmail")) $("gatewayEmail").focus();
      return;
    }

    try {
      const { authMod } = state.firebaseModules;
      await authMod.sendPasswordResetEmail(state.firebaseAuth, email);
      const okMsg = "✓ Password reset email sent. Check your inbox (and spam folder).";
      setGatewayMessage(okMsg, false);
      if (window.CV_APP) window.CV_APP.toast("✓ Reset email sent");
    } catch (err) {
      const msgs = {
        "auth/invalid-email": "Please enter a valid email address.",
        "auth/user-not-found": "No account found with this email.",
        "auth/too-many-requests": "Too many requests. Please wait a moment."
      };
      const text = msgs[err.code] || err.message.replace("Firebase: ", "");
      setGatewayMessage(text, true);
    }
  }

  /* =========================================================
     GOOGLE SIGN-IN (GATEWAY FORM)
  ========================================================= */
  async function handleGatewayGoogleAuth() {
    if (!state.firebaseAuth) {
      const msg = "Auth system loading. Please wait...";
      setGatewayMessage(msg, true);
      if (window.CV_APP) window.CV_APP.toast(msg, true);
      return;
    }

    setGatewayMessage("");
    const btn = $("gatewayGoogleBtn");
    if (btn) {
      btn.disabled = true;
      btn.textContent = "Opening...";
    }

    try {
      const { authMod, dbMod } = state.firebaseModules;
      const provider = new authMod.GoogleAuthProvider();
      provider.setCustomParameters({ prompt: "select_account" });

      const result = await authMod.signInWithPopup(state.firebaseAuth, provider);
      const user = result.user;

      await dbMod.setDoc(
        dbMod.doc(state.firebaseDb, "users", user.uid),
        {
          uid: user.uid,
          email: user.email || "",
          displayName: user.displayName || "",
          photoURL: user.photoURL || "",
          role: "user",
          updatedAt: dbMod.serverTimestamp()
        },
        { merge: true }
      );

      if (window.CV_APP) window.CV_APP.toast("✓ Signed in with Google!");
      closeGatewayModal();
    } catch (err) {
      const text = err.message.replace("Firebase: ", "");
      setGatewayMessage(text, true);
      if (window.CV_APP) window.CV_APP.toast("❌ " + text, true);
    } finally {
      if (btn) {
        btn.disabled = false;
        btn.innerHTML = '<svg width="18" height="18" viewBox="0 0 48 48"><path fill="#FFC107" d="M43.611 20.083H42V20H24v8h11.303c-1.649 4.657-6.08 8-11.303 8-6.627 0-12-5.373-12-12s5.373-12 12-12c3.059 0 5.842 1.154 7.961 3.039l5.657-5.657C34.046 6.053 29.268 4 24 4 12.955 4 4 12.955 4 24s8.955 20 20 20 20-8.955 20-20c0-1.341-.138-2.65-.389-3.917z"/><path fill="#FF3D00" d="M6.306 14.691l6.571 4.819C14.655 15.108 18.961 12 24 12c3.059 0 5.842 1.154 7.961 3.039l5.657-5.657C34.046 6.053 29.268 4 24 4 16.318 4 9.656 8.337 6.306 14.691z"/><path fill="#4CAF50" d="M24 44c5.166 0 9.86-1.977 13.409-5.192l-6.19-5.238A11.91 11.91 0 0 1 24 36c-5.202 0-9.619-3.317-11.283-7.946l-6.522 5.025C9.505 39.556 16.227 44 24 44z"/><path fill="#1976D2" d="M43.611 20.083H42V20H24v8h11.303a12.04 12.04 0 0 1-4.087 5.571l.003-.002 6.19 5.238C36.971 39.205 44 34 44 24c0-1.341-.138-2.65-.389-3.917z"/></svg> Continue with Google';
      }
    }
  }

  /* =========================================================
     LOGOUT
  ========================================================= */
  async function handleLogout() {
    if (!state.firebaseAuth) return;
    try {
      clearTimeout(state.cloudSaveTimer);
      await state.firebaseModules.authMod.signOut(state.firebaseAuth);
      clearLocalUserData();
      try { localStorage.removeItem(CFG.STORAGE_KEYS.LAST_UID); } catch (e) { /* ignore */ }
      if (window.CV_APP && window.CV_APP.toast) window.CV_APP.toast("Logged out");
    } catch (err) {
      console.error("Logout failed:", err);
    }
  }

  /* =========================================================
     BIND UI (Gateway Modal)
  ========================================================= */
  function bindAuthUI() {
    if (uiBound) return;
    uiBound = true;

    const gatewayForm = $("gatewayForm");
    const gatewaySubmit = $("gatewaySubmitBtn");

    function submitGateway() {
      const mode = (gatewaySubmit && gatewaySubmit.dataset.mode) || "signup";
      handleGatewayAuth(mode === "login");
    }

    if (gatewayForm) {
      gatewayForm.addEventListener("submit", function (e) {
        e.preventDefault();
        submitGateway();
      });
    } else if (gatewaySubmit) {
      gatewaySubmit.addEventListener("click", submitGateway);
    }

    const forgotBtn = $("gatewayForgotBtn");
    if (forgotBtn) {
      forgotBtn.addEventListener("click", handleForgotPassword);
    }

    // Gateway Google Button
    const gatewayGoogle = $("gatewayGoogleBtn");
    if (gatewayGoogle) {
      gatewayGoogle.addEventListener("click", handleGatewayGoogleAuth);
    }

    const logoutBtn = $("authLogoutBtn");
    if (logoutBtn) logoutBtn.addEventListener("click", handleLogout);
  }

  /* =========================================================
     EXPORTS
  ========================================================== */
  window.CV_AUTH = {
    init: initFirebase,
    bindUI: bindAuthUI,
    closeAuth: closeGatewayModal,
    setGatewayMessage,
    saveCloudVault,
    loadCloudVault,
    scheduleCloudSave,
    handleLogout
  };

  // Auto Init (guarded against duplicate invocation)
  initFirebase();
  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", bindAuthUI);
  } else {
    bindAuthUI();
  }

  console.log("🎬 CineVault Auth module loaded");

})();