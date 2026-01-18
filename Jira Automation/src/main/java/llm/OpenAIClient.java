package llm;

import okhttp3.*;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Map;

public class OpenAIClient {

    private final OkHttpClient client;
    private final String apiKey;

    public OpenAIClient() {
        this.apiKey = System.getenv("OPENAI_API_KEY");

        if (this.apiKey == null || this.apiKey.isBlank()) {
            throw new RuntimeException("OPENAI_API_KEY environment variable is not set");
        }

        this.client = new OkHttpClient.Builder()
                .connectTimeout(Duration.ofSeconds(30))
                .readTimeout(Duration.ofSeconds(120)) 
                .writeTimeout(Duration.ofSeconds(120))
                .callTimeout(Duration.ofSeconds(180)) 
                .retryOnConnectionFailure(true)
                .build();
    }

    public String chat(String prompt) throws Exception {

        ObjectMapper mapper = new ObjectMapper();

        Map<String, Object> body = Map.of(
                "model", "gpt-4o-mini",
                "messages", new Object[] {
                        Map.of("role", "user", "content", prompt)
                });

        Request request = new Request.Builder()
                .url("https://api.openai.com/v1/chat/completions")
                .post(RequestBody.create(
                        mapper.writeValueAsString(body),
                        MediaType.parse("application/json")))
                .addHeader("Authorization", "Bearer " + apiKey)
                .addHeader("Content-Type", "application/json")
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new RuntimeException("OpenAI error: " + response.code() + " " + response.body().string());
            }
            return response.body().string();
        }
    }
}
