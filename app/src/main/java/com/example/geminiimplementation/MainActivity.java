package com.example.geminiimplementation;

import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.util.Log;
import android.widget.Button;
import android.widget.EditText;


import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class MainActivity extends AppCompatActivity {

    private EditText editPrompt;
    private Button button;
    private RecyclerView recyclerView;
    private ChatAdapter adapter;
    private List<ChatMessage> chatMessages = new ArrayList<>();

    private static final int VOICE_REQUEST_CODE = 100;
    private Button voiceButton;

    private static final String GEMINI_API_KEY = "AIzaSyBREb4Q90NmpSvX9fFBwTLzXmolWdbZSa8"; // TODO: Secure this key
    private OkHttpClient client = new OkHttpClient();
    private Gson gson = new Gson();

    private static final String MODEL_NAME = "gemini-1.5-flash-latest";
    private static final String ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/models/" + MODEL_NAME + ":generateContent";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);


        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.recyclerView), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        recyclerView = findViewById(R.id.recyclerView);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ChatAdapter(chatMessages);
        recyclerView.setAdapter(adapter);

        editPrompt = findViewById(R.id.editTextText);
        button = findViewById(R.id.button);
        voiceButton = findViewById(R.id.voiceButton);


        if (voiceButton != null) {
            voiceButton.setOnClickListener(v -> {
                Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());

                try {
                    startActivityForResult(intent, VOICE_REQUEST_CODE);
                } catch (Exception e) {

                    chatMessages.add(new ChatMessage("Speech recognition not supported or error: " + e.getMessage(), false));
                    adapter.notifyItemInserted(chatMessages.size() - 1);
                    recyclerView.scrollToPosition(chatMessages.size() - 1);
                }
            });
        } else {

            Log.e("MainActivity", "Voice button not found in layout!");
        }


        button.setOnClickListener(v -> {
            String prompt = editPrompt.getText().toString().trim();
            if (!prompt.isEmpty()) {
                chatMessages.add(new ChatMessage(prompt, true));
                adapter.notifyItemInserted(chatMessages.size() - 1);
                recyclerView.scrollToPosition(chatMessages.size() - 1);

                sendToGemini(prompt);
                editPrompt.setText("");
            } else {
                chatMessages.add(new ChatMessage("Please enter a prompt.", false)); // Corrected message
                adapter.notifyItemInserted(chatMessages.size() - 1);
                recyclerView.scrollToPosition(chatMessages.size() - 1);
            }
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == VOICE_REQUEST_CODE && resultCode == RESULT_OK) {
            if (data != null) {
                ArrayList<String> result = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (result != null && !result.isEmpty()) {
                    editPrompt.setText(result.get(0));
                }
            }
        }
    }

    private void sendToGemini(String prompt) {

        JsonObject root = new JsonObject();
        JsonArray contentsArray = new JsonArray();
        JsonObject contentObj = new JsonObject();
        JsonArray partsArray = new JsonArray();
        JsonObject partObj = new JsonObject();

        partObj.addProperty("text", prompt);
        partsArray.add(partObj);
        contentObj.add("parts", partsArray);
        contentsArray.add(contentObj);
        root.add("contents", contentsArray);

        String jsonBody = gson.toJson(root);

        MediaType JSON = MediaType.get("application/json; charset=utf-8");
        RequestBody body = RequestBody.create(jsonBody, JSON);

        Request request = new Request.Builder()
                .url(ENDPOINT)
                .addHeader("x-goog-api-key", GEMINI_API_KEY)
                .addHeader("Content-Type", "application/json")
                .post(body)
                .build();

        // Send request
        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                runOnUiThread(() -> {
                    chatMessages.add(new ChatMessage("Request failed: " + e.getMessage(), false));
                    adapter.notifyItemInserted(chatMessages.size() - 1);
                    recyclerView.scrollToPosition(chatMessages.size() - 1);
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                final String respStr = response.body() != null ? response.body().string() : "";

                runOnUiThread(() -> {
                    if (response.isSuccessful()) {
                        try {
                            JsonObject jsonResponse = gson.fromJson(respStr, JsonObject.class);
                            String generatedText = jsonResponse.getAsJsonArray("candidates")
                                    .get(0).getAsJsonObject()
                                    .getAsJsonObject("content")
                                    .getAsJsonArray("parts")
                                    .get(0).getAsJsonObject()
                                    .get("text").getAsString();

                            chatMessages.add(new ChatMessage(generatedText, false));
                            adapter.notifyItemInserted(chatMessages.size() - 1);
                            recyclerView.scrollToPosition(chatMessages.size() - 1);
                        } catch (Exception e) {
                            chatMessages.add(new ChatMessage("Failed to parse response: " + e.getMessage() + "\nRaw: " + respStr, false));
                            adapter.notifyItemInserted(chatMessages.size() - 1);
                            recyclerView.scrollToPosition(chatMessages.size() - 1);
                        }
                    } else {
                        chatMessages.add(new ChatMessage("Error: " + response.code() + "\n" + respStr, false));
                        adapter.notifyItemInserted(chatMessages.size() - 1);
                        recyclerView.scrollToPosition(chatMessages.size() - 1);
                    }
                });

                if (response.body() != null) {
                    response.body().close();
                }
            }
        });
    }
}
