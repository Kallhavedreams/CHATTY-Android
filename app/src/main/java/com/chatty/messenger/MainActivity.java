package com.chatty.messenger;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.PermissionRequest;
import android.webkit.WebSettings;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.NoCredentialException;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;

import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;

import java.util.concurrent.Executor;

public class MainActivity extends Activity {

    private WebView webView;
    private CredentialManager credentialManager;
    private FirebaseAuth firebaseAuth;

    private static final String CHAT_URL =
        "https://cheap-memorial-accent-terrain.trycloudflare.com/";

    private static final String TAG = "CHATTY_LOGIN";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        );

        credentialManager = CredentialManager.create(this);
        firebaseAuth = FirebaseAuth.getInstance();

        webView = new WebView(this);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setDatabaseEnabled(true);

        webView.addJavascriptInterface(new AndroidGoogleLogin(), "AndroidGoogleLogin");

        webView.setWebViewClient(new WebViewClient());

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                request.grant(request.getResources());
            }
        });

        webView.loadUrl(CHAT_URL);
        setContentView(webView);
    }

    public class AndroidGoogleLogin {

        @JavascriptInterface
        public void signIn() {
            runOnUiThread(() -> startGoogleSignIn());
        }
    }

    private void startGoogleSignIn() {
        try {
            String webClientId = getString(R.string.default_web_client_id);

            GetGoogleIdOption googleIdOption =
                new GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(webClientId)
                    .setAutoSelectEnabled(false)
                    .build();

            GetCredentialRequest request =
                new GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build();

            credentialManager.getCredentialAsync(
                this,
                request,
                null,
                getMainExecutor(),
                new androidx.credentials.CredentialManagerCallback<GetCredentialResponse, androidx.credentials.exceptions.GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse result) {
                        handleGoogleCredential(result.getCredential());
                    }

                    @Override
                    public void onError(
                        androidx.credentials.exceptions.GetCredentialException e
                    ) {
                        if (e instanceof NoCredentialException) {
                            startGoogleButtonFallback(webClientId);
                        } else {
                            sendError(e.getMessage());
                        }
                    }
                }
            );

        } catch (Exception e) {
            Log.e(TAG, "Google Sign-In error", e);
            sendError("Gagal membuka pemilih akun Google: " + e.getMessage());
        }
    }

    private void startGoogleButtonFallback(String webClientId) {
        try {
            GetSignInWithGoogleOption option =
                new GetSignInWithGoogleOption.Builder(webClientId).build();

            GetCredentialRequest request =
                new GetCredentialRequest.Builder()
                    .addCredentialOption(option)
                    .build();

            credentialManager.getCredentialAsync(
                this,
                request,
                null,
                getMainExecutor(),
                new androidx.credentials.CredentialManagerCallback<GetCredentialResponse, androidx.credentials.exceptions.GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse result) {
                        handleGoogleCredential(result.getCredential());
                    }

                    @Override
                    public void onError(
                        androidx.credentials.exceptions.GetCredentialException e
                    ) {
                        Log.e(TAG, "Google fallback failed", e);
                        sendError("Login Google gagal: " + e.getMessage());
                    }
                }
            );

        } catch (Exception e) {
            Log.e(TAG, "Google fallback error", e);
            sendError("Gagal membuka login Google: " + e.getMessage());
        }
    }

    private void handleGoogleCredential(Credential credential) {
        if (credential instanceof CustomCredential &&
            GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(
                ((CustomCredential) credential).getType()
            )) {

            GoogleIdTokenCredential googleCredential =
                GoogleIdTokenCredential.createFrom(
                    ((CustomCredential) credential).getData()
                );

            AuthCredential firebaseCredential =
                GoogleAuthProvider.getCredential(
                    googleCredential.getIdToken(),
                    null
                );

            firebaseAuth.signInWithCredential(firebaseCredential)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful()) {
                        FirebaseUser user = firebaseAuth.getCurrentUser();

                        if (user != null) {
                            user.getIdToken(true).addOnCompleteListener(tokenTask -> {
                                if (tokenTask.isSuccessful() &&
                                    tokenTask.getResult() != null) {
                                    sendToken(tokenTask.getResult().getToken());
                                } else {
                                    sendError("Gagal mengambil Firebase ID Token.");
                                }
                            });
                        } else {
                            sendError("Akun Firebase tidak ditemukan.");
                        }
                    } else {
                        sendError(
                            task.getException() != null
                                ? task.getException().getMessage()
                                : "Autentikasi Firebase gagal."
                        );
                    }
                });

        } else {
            sendError("Jenis kredensial Google tidak didukung.");
        }
    }

    private void sendToken(String token) {
        String safeToken = org.json.JSONObject.quote(token);

        runOnUiThread(() -> {
            if (webView != null) {
                webView.evaluateJavascript(
                    "window.onNativeGoogleLoginSuccess && window.onNativeGoogleLoginSuccess("
                        + safeToken + ");",
                    null
                );
            }
        });
    }

    private void sendError(String error) {
        String safeError = org.json.JSONObject.quote(
            error != null ? error : "Login Google dibatalkan atau gagal."
        );

        runOnUiThread(() -> {
            if (webView != null) {
                webView.evaluateJavascript(
                    "window.onNativeGoogleLoginError && window.onNativeGoogleLoginError("
                        + safeError + ");",
                    null
                );
            }
        });
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
