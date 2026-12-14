import { initializeApp } from "https://www.gstatic.com/firebasejs/12.6.0/firebase-app.js";
import {
  getAuth,
  GoogleAuthProvider,
  signInWithPopup
} from "https://www.gstatic.com/firebasejs/12.6.0/firebase-auth.js";

const firebaseConfig = {
  apiKey: "AIzaSyB2w2YmBRBFSAm9oBbZHlAPXAo4_sBxHM0",
  authDomain: "chatty-26.firebaseapp.com",
  projectId: "chatty-26",
  storageBucket: "chatty-26.firebasestorage.app",
  messagingSenderId: "808131747580",
  appId: "1:808131747580:web:16b9dbbac821014f9e4179",
  measurementId: "G-FZ81TDVWEJ"
};

const app = initializeApp(firebaseConfig);
const auth = getAuth(app);
const provider = new GoogleAuthProvider();
provider.setCustomParameters({ prompt: "select_account" });

const button = document.getElementById("google-login");
const message = document.getElementById("login-message");

async function submitFirebaseToken(idToken) {
  const response = await fetch("/auth/firebase", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    credentials: "same-origin",
    body: JSON.stringify({ idToken })
  });

  const data = await response.json();

  if (!response.ok) {
    throw new Error(data.error || "Login gagal.");
  }

  message.textContent = "Login berhasil. Membuka CHATTY...";
  window.location.href = data.redirect || "/";
}

window.onNativeGoogleLoginSuccess = async (idToken) => {
  try {
    message.textContent = "Memverifikasi akun Google...";
    await submitFirebaseToken(idToken);
  } catch (error) {
    console.error("CHATTY login:", error);
    message.textContent = error.message || "Login gagal.";
    button.disabled = false;
  }
};

window.onNativeGoogleLoginError = (error) => {
  message.textContent = error || "Login Google dibatalkan atau gagal.";
  button.disabled = false;
};

button.addEventListener("click", async () => {
  button.disabled = true;
  message.textContent = "Menghubungkan ke Google...";

  try {
    if (window.AndroidGoogleLogin &&
        typeof window.AndroidGoogleLogin.signIn === "function") {
      window.AndroidGoogleLogin.signIn();
      return;
    }

    const result = await signInWithPopup(auth, provider);
    const idToken = await result.user.getIdToken();
    await submitFirebaseToken(idToken);

  } catch (error) {
    console.error("CHATTY login:", error);
    message.textContent = error.message || "Terjadi kesalahan saat login.";
    button.disabled = false;
  }
});
