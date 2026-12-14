package com.chatty.messenger;

import android.app.Activity;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.webkit.WebView;
import android.webkit.CookieManager;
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
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.concurrent.Executor;

public class MainActivity extends Activity {

    private WebView webView;
    private CredentialManager credentialManager;
    private FirebaseAuth firebaseAuth;
    private boolean webPageReady = false;
    private String pendingNativeCallAction = null;
    private PermissionRequest pendingWebPermissionRequest;

    private static final String CHAT_URL =
        "https://tennessee-cult-register-destiny.trycloudflare.com/";

    private static final String TAG = "CHATTY_LOGIN";

    private void handleIncomingCallIntent(android.content.Intent intent) {
        if (intent == null) return;

        String action = intent.getAction();

        if ("com.chatty.messenger.INCOMING_CALL".equals(action)) {
            pendingNativeCallAction = "open";
        } else if ("com.chatty.messenger.ACCEPT_CALL".equals(action)) {
            pendingNativeCallAction = "accept";
        } else if ("com.chatty.messenger.REJECT_CALL".equals(action)) {
            pendingNativeCallAction = "reject";
        } else {
            return;
        }

        intent.setAction(null);
        runPendingNativeCallAction();
    }

    private void runPendingNativeCallAction() {
        if (!webPageReady || webView == null ||
                pendingNativeCallAction == null) {
            return;
        }

        String action = pendingNativeCallAction;
        pendingNativeCallAction = null;

        webView.postDelayed(() -> {
            if (webView == null) return;

            String script =
                "if (typeof window.handleNativeCallAction === 'function') {" +
                "window.handleNativeCallAction('" + action + "');" +
                "} else if (typeof window.refreshPendingCalls === 'function') {" +
                "window.refreshPendingCalls();" +
                "}";

            webView.evaluateJavascript(script, null);
        }, 500);
    }

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingCallIntent(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        );

        credentialManager = CredentialManager.create(this);
        firebaseAuth = FirebaseAuth.getInstance();

        webView = new WebView(this);

        // Persistent session cookies for CHATTY
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setDatabaseEnabled(true);

        webView.addJavascriptInterface(new AndroidGoogleLogin(), "AndroidGoogleLogin");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                webPageReady = true;
                registerFcmTokenWithWebView();
                runPendingNativeCallAction();
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                runOnUiThread(() -> {
                    boolean needsAudio = false;
                    boolean needsCamera = false;

                    for (String resource : request.getResources()) {
                        if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) {
                            needsAudio = true;
                        }
                        if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) {
                            needsCamera = true;
                        }
                    }

                    java.util.ArrayList<String> permissions = new java.util.ArrayList<>();

                    if (needsAudio && Build.VERSION.SDK_INT >= 23 &&
                            checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                            != PackageManager.PERMISSION_GRANTED) {
                        permissions.add(Manifest.permission.RECORD_AUDIO);
                    }

                    if (needsCamera && Build.VERSION.SDK_INT >= 23 &&
                            checkSelfPermission(Manifest.permission.CAMERA)
                            != PackageManager.PERMISSION_GRANTED) {
                        permissions.add(Manifest.permission.CAMERA);
                    }

                    if (permissions.isEmpty()) {
                        request.grant(request.getResources());
                    } else {
                        pendingWebPermissionRequest = request;
                        requestPermissions(
                                permissions.toArray(new String[0]),
                                2002
                        );
                    }
                });
            }

            @Override
            public void onPermissionRequestCanceled(PermissionRequest request) {
                if (pendingWebPermissionRequest == request) {
                    pendingWebPermissionRequest = null;
                }
            }
        });

        webView.loadUrl(CHAT_URL);
        setContentView(webView);
        requestNotificationPermission();
        handleIncomingCallIntent(getIntent());

    }



    @Override
    protected void onPause() {
        CookieManager.getInstance().flush();
        super.onPause();
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    1001
            );
        }
    }

    private void registerFcmTokenWithWebView() {
        if (webView == null) return;

        FirebaseMessaging.getInstance().getToken()
            .addOnCompleteListener(this, task -> {
                if (!task.isSuccessful() || task.getResult() == null) {
                    Log.e(TAG, "Gagal mengambil token FCM", task.getException());
                    return;
                }

                String token = org.json.JSONObject.quote(task.getResult());

                runOnUiThread(() -> {
                    if (webView == null) return;

                    String script =
                        "(async function() {" +
                        "try {" +
                        "const r = await fetch('/api/fcm-token', {" +
                        "method: 'POST'," +
                        "credentials: 'same-origin'," +
                        "headers: {'Content-Type': 'application/json'}," +
                        "body: JSON.stringify({token: " + token + "})" +
                        "});" +
                        "if (r.ok) console.log('CHATTY FCM token tersimpan');" +
                        "} catch(e) { console.error('FCM registration:', e); }" +
                        "})();";

                    webView.evaluateJavascript(script, null);
                });
            });
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            @NonNull String[] permissions,
            @NonNull int[] grantResults
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == 2002 && pendingWebPermissionRequest != null) {
            boolean granted = grantResults.length > 0;

            for (int result : grantResults) {
                if (result != PackageManager.PERMISSION_GRANTED) {
                    granted = false;
                    break;
                }
            }

            if (granted) {
                pendingWebPermissionRequest.grant(
                        pendingWebPermissionRequest.getResources()
                );
            } else {
                pendingWebPermissionRequest.deny();
            }

            pendingWebPermissionRequest = null;
        }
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
