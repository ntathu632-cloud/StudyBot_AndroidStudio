package com.example.studybot.api;

import com.example.studybot.BuildConfig;
import com.example.studybot.model.ChatMessage;
import com.example.studybot.utils.ErrorHandler;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class GeminiApi {

    // ── Gemini (primary) ──────────────────────────────────────────────────────
    public static final String API_KEY = BuildConfig.GEMINI_API_KEY;
    private static final String MODEL    = "gemini-2.5-flash-lite";
    private static final String BASE_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/";

    // ── Groq (fallback khi Gemini trả 429) ────────────────────────────────────
    private static final String GROQ_KEY   = BuildConfig.GROQ_API_KEY;
    private static final String GROQ_MODEL = "llama-3.3-70b-versatile";
    private static final String GROQ_URL   =
            "https://api.groq.com/openai/v1/chat/completions";

    // ─────────────────────────────────────────────
    //  Interfaces
    // ─────────────────────────────────────────────

    public interface StreamCallback {
        void onChunk(String chunk);
        void onComplete();
        void onError(String error);
    }

    public interface SimpleCallback {
        void onResult(String result);
        void onError(String error);
    }

    // ─────────────────────────────────────────────
    //  Streaming chat (SSE)
    // ─────────────────────────────────────────────

    public static void streamMessage(List<ChatMessage> history, StreamCallback cb) {
        new Thread(() -> {
            try {
                String endpoint = BASE_URL + MODEL +
                        ":streamGenerateContent?alt=sse&key=" + API_KEY;
                HttpURLConnection conn = openPost(endpoint, buildChatBody(history), 180_000);
                int code = conn.getResponseCode();
                if (code == 429) {
                    groqStreamMessage(history, cb);
                    return;
                }
                if (code != 200) {
                    cb.onError(ErrorHandler.handle(code, readErrorBody(conn)));
                    return;
                }
                readGeminiStream(conn, cb);
            } catch (Exception e) { cb.onError(ErrorHandler.handle(e)); }
        }).start();
    }

    // ─────────────────────────────────────────────
    //  Streaming chat with image (multimodal, SSE)
    // ─────────────────────────────────────────────

    public static void streamMessageWithImage(List<ChatMessage> history,
                                              String imageBase64, String mimeType,
                                              StreamCallback cb) {
        new Thread(() -> {
            try {
                String endpoint = BASE_URL + MODEL +
                        ":streamGenerateContent?alt=sse&key=" + API_KEY;
                HttpURLConnection conn = openPost(endpoint,
                        buildChatBodyWithImage(history, imageBase64, mimeType), 180_000);
                int code = conn.getResponseCode();
                if (code == 429) {
                    groqStreamMessageWithImage(history, imageBase64, mimeType, cb);
                    return;
                }
                if (code != 200) {
                    cb.onError(ErrorHandler.handle(code, readErrorBody(conn)));
                    return;
                }
                readGeminiStream(conn, cb);
            } catch (Exception e) { cb.onError(ErrorHandler.handle(e)); }
        }).start();
    }

    // ─────────────────────────────────────────────
    //  Auto-generate session title
    // ─────────────────────────────────────────────

    public static void generateTitle(String firstUserMessage, String firstBotReply,
                                     SimpleCallback cb) {
        new Thread(() -> {
            try {
                String endpoint = BASE_URL + MODEL + ":generateContent?key=" + API_KEY;
                String prompt = PromptManager.getTitlePrompt(
                        firstUserMessage,
                        firstBotReply.substring(0, Math.min(200, firstBotReply.length())));

                JSONObject body = new JSONObject();
                JSONArray contents = new JSONArray();
                JSONObject msg = new JSONObject();
                msg.put("role", "user");
                JSONArray parts = new JSONArray();
                parts.put(new JSONObject().put("text", prompt));
                msg.put("parts", parts);
                contents.put(msg);
                body.put("contents", contents);
                JSONObject genConfig = new JSONObject();
                genConfig.put("maxOutputTokens", 50);
                genConfig.put("temperature", 0.3);
                body.put("generationConfig", genConfig);

                HttpURLConnection conn = openPost(endpoint, body);
                int code = conn.getResponseCode();
                if (code == 429) {
                    groqNonStreamCall(prompt, 0.3, 50, 60_000, cb);
                    return;
                }
                if (code != 200) {
                    cb.onError(ErrorHandler.handle(code, readErrorBody(conn)));
                    return;
                }
                cb.onResult(readGeminiNonStreamText(conn));
            } catch (Exception e) { cb.onError(ErrorHandler.handle(e)); }
        }).start();
    }

    // ─────────────────────────────────────────────
    //  Generate study plan (non-streaming)
    // ─────────────────────────────────────────────

    public static void generateStudyPlan(String topic, String duration, String level,
                                         SimpleCallback cb) {
        new Thread(() -> {
            try {
                String endpoint = BASE_URL + MODEL + ":generateContent?key=" + API_KEY;
                String prompt   = PromptManager.getStudyPlanPrompt(topic, duration, level);

                JSONObject body    = new JSONObject();
                JSONArray contents = new JSONArray();
                JSONObject msg     = new JSONObject();
                msg.put("role", "user");
                JSONArray parts = new JSONArray();
                parts.put(new JSONObject().put("text", prompt));
                msg.put("parts", parts);
                contents.put(msg);
                body.put("contents", contents);
                JSONObject genConfig = new JSONObject();
                genConfig.put("temperature", 0.3);
                genConfig.put("maxOutputTokens", 2048);
                body.put("generationConfig", genConfig);

                HttpURLConnection conn = openPost(endpoint, body);
                int code = conn.getResponseCode();
                if (code == 429) {
                    groqNonStreamCall(prompt, 0.3, 2048, 60_000, cb);
                    return;
                }
                if (code != 200) {
                    cb.onError(ErrorHandler.handle(code, readErrorBody(conn)));
                    return;
                }
                cb.onResult(readGeminiNonStreamText(conn));
            } catch (Exception e) { cb.onError(ErrorHandler.handle(e)); }
        }).start();
    }

    // ─────────────────────────────────────────────
    //  Generate lesson content (non-streaming)
    // ─────────────────────────────────────────────

    public static void generateLessonContent(String roadmapTitle, String topic, String level,
                                             int day, String lessonTitle, SimpleCallback cb) {
        new Thread(() -> {
            try {
                String endpoint = BASE_URL + MODEL + ":generateContent?key=" + API_KEY;
                String prompt   = PromptManager.getLessonContentPrompt(
                        roadmapTitle, topic, level, day, lessonTitle);

                JSONObject body    = new JSONObject();
                JSONArray contents = new JSONArray();
                JSONObject msg     = new JSONObject();
                msg.put("role", "user");
                JSONArray parts = new JSONArray();
                parts.put(new JSONObject().put("text", prompt));
                msg.put("parts", parts);
                contents.put(msg);
                body.put("contents", contents);
                JSONObject genConfig = new JSONObject();
                genConfig.put("temperature", 0.4);
                genConfig.put("maxOutputTokens", 4096);
                body.put("generationConfig", genConfig);

                HttpURLConnection conn = openPost(endpoint, body, 120_000);
                int code = conn.getResponseCode();
                if (code == 429) {
                    groqNonStreamCall(prompt, 0.4, 4096, 120_000, cb);
                    return;
                }
                if (code != 200) {
                    cb.onError(ErrorHandler.handle(code, readErrorBody(conn)));
                    return;
                }
                cb.onResult(readGeminiNonStreamText(conn));
            } catch (Exception e) { cb.onError(ErrorHandler.handle(e)); }
        }).start();
    }

    // ─────────────────────────────────────────────
    //  Groq fallback — streaming
    //  Gọi từ trong Thread của Gemini khi nhận 429
    // ─────────────────────────────────────────────

    private static void groqStreamMessage(List<ChatMessage> history, StreamCallback cb) {
        try {
            HttpURLConnection conn = openGroqPost(buildGroqChatBody(history), 180_000);
            int code = conn.getResponseCode();
            if (code != 200) {
                cb.onError(ErrorHandler.handle(code, readErrorBody(conn)));
                return;
            }
            readGroqStream(conn, cb);
        } catch (Exception e) { cb.onError(ErrorHandler.handle(e)); }
    }

    private static void groqStreamMessageWithImage(List<ChatMessage> history,
                                                    String imageBase64, String mimeType,
                                                    StreamCallback cb) {
        try {
            HttpURLConnection conn = openGroqPost(
                    buildGroqChatBodyWithImage(history, imageBase64, mimeType), 180_000);
            int code = conn.getResponseCode();
            if (code != 200) {
                cb.onError(ErrorHandler.handle(code, readErrorBody(conn)));
                return;
            }
            readGroqStream(conn, cb);
        } catch (Exception e) { cb.onError(ErrorHandler.handle(e)); }
    }

    // ─────────────────────────────────────────────
    //  Groq fallback — non-streaming
    // ─────────────────────────────────────────────

    private static void groqNonStreamCall(String prompt, double temperature,
                                          int maxTokens, int readTimeoutMs,
                                          SimpleCallback cb) {
        try {
            JSONArray messages = new JSONArray();
            messages.put(new JSONObject().put("role", "user").put("content", prompt));
            JSONObject body = new JSONObject()
                    .put("model", GROQ_MODEL)
                    .put("messages", messages)
                    .put("stream", false)
                    .put("temperature", temperature)
                    .put("max_tokens", maxTokens);

            HttpURLConnection conn = openGroqPost(body, readTimeoutMs);
            int code = conn.getResponseCode();
            if (code != 200) {
                cb.onError(ErrorHandler.handle(code, readErrorBody(conn)));
                return;
            }
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            String content = new JSONObject(sb.toString())
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                    .trim();
            cb.onResult(content);
        } catch (Exception e) { cb.onError(ErrorHandler.handle(e)); }
    }

    // ─────────────────────────────────────────────
    //  Gemini helpers
    // ─────────────────────────────────────────────

    private static JSONObject buildChatBody(List<ChatMessage> history) throws Exception {
        JSONObject systemInstruction = new JSONObject();
        JSONArray sysParts = new JSONArray();
        sysParts.put(new JSONObject().put("text", PromptManager.getSystemPrompt()));
        systemInstruction.put("parts", sysParts);

        JSONArray contents = new JSONArray();
        for (ChatMessage msg : history) {
            if (msg.getType() == ChatMessage.TYPE_TYPING) continue;
            String role = msg.getType() == ChatMessage.TYPE_USER ? "user" : "model";
            JSONObject content = new JSONObject();
            content.put("role", role);
            JSONArray parts = new JSONArray();
            parts.put(new JSONObject().put("text", msg.getText()));
            content.put("parts", parts);
            contents.put(content);
        }

        JSONObject genConfig = new JSONObject();
        genConfig.put("temperature", 0.7);
        genConfig.put("maxOutputTokens", 8192);

        JSONObject body = new JSONObject();
        body.put("system_instruction", systemInstruction);
        body.put("contents", contents);
        body.put("generationConfig", genConfig);
        return body;
    }

    private static JSONObject buildChatBodyWithImage(List<ChatMessage> history,
                                                     String imageBase64,
                                                     String mimeType) throws Exception {
        int lastUserIdx = -1;
        for (int i = history.size() - 1; i >= 0; i--) {
            if (history.get(i).getType() == ChatMessage.TYPE_USER) {
                lastUserIdx = i;
                break;
            }
        }

        JSONObject systemInstruction = new JSONObject();
        JSONArray sysParts = new JSONArray();
        sysParts.put(new JSONObject().put("text", PromptManager.getSystemPrompt()));
        systemInstruction.put("parts", sysParts);

        JSONArray contents = new JSONArray();
        for (int i = 0; i < history.size(); i++) {
            ChatMessage msg = history.get(i);
            if (msg.getType() == ChatMessage.TYPE_TYPING) continue;
            String role = msg.getType() == ChatMessage.TYPE_USER ? "user" : "model";
            JSONObject content = new JSONObject();
            content.put("role", role);
            JSONArray parts = new JSONArray();

            if (i == lastUserIdx) {
                JSONObject inlineData = new JSONObject();
                inlineData.put("mimeType", mimeType);
                inlineData.put("data", imageBase64);
                parts.put(new JSONObject().put("inlineData", inlineData));
            }

            if (!msg.getText().isEmpty()) {
                parts.put(new JSONObject().put("text", msg.getText()));
            } else if (i != lastUserIdx) {
                continue;
            }

            content.put("parts", parts);
            contents.put(content);
        }

        JSONObject genConfig = new JSONObject();
        genConfig.put("temperature", 0.7);
        genConfig.put("maxOutputTokens", 8192);

        JSONObject body = new JSONObject();
        body.put("system_instruction", systemInstruction);
        body.put("contents", contents);
        body.put("generationConfig", genConfig);
        return body;
    }

    private static void readGeminiStream(HttpURLConnection conn, StreamCallback cb)
            throws Exception {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(conn.getInputStream()));
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.startsWith("data: ")) {
                String json = line.substring(6).trim();
                if (json.equals("[DONE]")) break;
                String chunk = extractGeminiText(json);
                if (chunk != null && !chunk.isEmpty()) cb.onChunk(chunk);
            }
        }
        cb.onComplete();
    }

    private static String readGeminiNonStreamText(HttpURLConnection conn) throws Exception {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(conn.getInputStream()));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) sb.append(line);
        return new JSONObject(sb.toString())
                .getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
                .trim();
    }

    private static HttpURLConnection openPost(String endpoint, JSONObject body) throws Exception {
        return openPost(endpoint, body, 60_000);
    }

    private static HttpURLConnection openPost(String endpoint, JSONObject body,
                                              int readTimeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setDoOutput(true);
        conn.setConnectTimeout(15_000);
        conn.setReadTimeout(readTimeoutMs);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        return conn;
    }

    private static String extractGeminiText(String json) {
        try {
            return new JSONObject(json)
                    .getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text");
        } catch (Exception e) { return null; }
    }

    // ─────────────────────────────────────────────
    //  Groq helpers
    // ─────────────────────────────────────────────

    private static JSONObject buildGroqChatBody(List<ChatMessage> history) throws Exception {
        JSONArray messages = new JSONArray();
        messages.put(new JSONObject()
                .put("role", "system")
                .put("content", PromptManager.getSystemPrompt()));
        for (ChatMessage msg : history) {
            if (msg.getType() == ChatMessage.TYPE_TYPING) continue;
            String role = msg.getType() == ChatMessage.TYPE_USER ? "user" : "assistant";
            messages.put(new JSONObject()
                    .put("role", role)
                    .put("content", msg.getText()));
        }
        return new JSONObject()
                .put("model", GROQ_MODEL)
                .put("messages", messages)
                .put("stream", true)
                .put("temperature", 0.7)
                .put("max_tokens", 8192);
    }

    private static JSONObject buildGroqChatBodyWithImage(List<ChatMessage> history,
                                                         String imageBase64,
                                                         String mimeType) throws Exception {
        int lastUserIdx = -1;
        for (int i = history.size() - 1; i >= 0; i--) {
            if (history.get(i).getType() == ChatMessage.TYPE_USER) {
                lastUserIdx = i;
                break;
            }
        }

        JSONArray messages = new JSONArray();
        messages.put(new JSONObject()
                .put("role", "system")
                .put("content", PromptManager.getSystemPrompt()));
        for (int i = 0; i < history.size(); i++) {
            ChatMessage msg = history.get(i);
            if (msg.getType() == ChatMessage.TYPE_TYPING) continue;
            String role = msg.getType() == ChatMessage.TYPE_USER ? "user" : "assistant";
            if (i == lastUserIdx) {
                JSONArray content = new JSONArray();
                content.put(new JSONObject()
                        .put("type", "image_url")
                        .put("image_url", new JSONObject()
                                .put("url", "data:" + mimeType + ";base64," + imageBase64)));
                if (!msg.getText().isEmpty()) {
                    content.put(new JSONObject()
                            .put("type", "text")
                            .put("text", msg.getText()));
                }
                messages.put(new JSONObject().put("role", role).put("content", content));
            } else {
                if (msg.getText().isEmpty()) continue;
                messages.put(new JSONObject()
                        .put("role", role)
                        .put("content", msg.getText()));
            }
        }
        return new JSONObject()
                .put("model", GROQ_MODEL)
                .put("messages", messages)
                .put("stream", true)
                .put("temperature", 0.7)
                .put("max_tokens", 8192);
    }

    private static void readGroqStream(HttpURLConnection conn, StreamCallback cb)
            throws Exception {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(conn.getInputStream()));
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.startsWith("data: ")) {
                String json = line.substring(6).trim();
                if (json.equals("[DONE]")) break;
                String chunk = extractGroqChunk(json);
                if (chunk != null && !chunk.isEmpty()) cb.onChunk(chunk);
            }
        }
        cb.onComplete();
    }

    private static HttpURLConnection openGroqPost(JSONObject body,
                                                   int readTimeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(GROQ_URL).openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Authorization", "Bearer " + GROQ_KEY);
        conn.setDoOutput(true);
        conn.setConnectTimeout(15_000);
        conn.setReadTimeout(readTimeoutMs);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        return conn;
    }

    private static String extractGroqChunk(String json) {
        try {
            JSONArray choices = new JSONObject(json).getJSONArray("choices");
            if (choices.length() == 0) return null;
            JSONObject delta = choices.getJSONObject(0).optJSONObject("delta");
            if (delta == null) return null;
            return delta.optString("content", null);
        } catch (Exception e) { return null; }
    }

    private static String readErrorBody(HttpURLConnection conn) {
        try {
            BufferedReader err = new BufferedReader(
                    new InputStreamReader(conn.getErrorStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = err.readLine()) != null) sb.append(line);
            return sb.toString();
        } catch (Exception e) { return ""; }
    }
}
