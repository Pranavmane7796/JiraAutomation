package agents;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import graph.AgentNode;
import graph.AgentState;
import okhttp3.*;

import java.util.Base64;

public class JiraReaderAgent implements AgentNode {

    private final OkHttpClient client = new OkHttpClient();
    private final ObjectMapper mapper = new ObjectMapper();

    private final String baseUrl;
    private final String email;
    private final String apiToken;

    public JiraReaderAgent() {
        this.baseUrl = System.getenv("JIRA_BASE_URL");
        this.email = System.getenv("JIRA_EMAIL");
        this.apiToken = System.getenv("JIRA_API_TOKEN");

        if (baseUrl == null || email == null || apiToken == null) {
            throw new RuntimeException("Jira environment variables not set");
        }
    }

    @Override
    public AgentState execute(AgentState state) throws Exception {

        String jiraKey = state.get("jiraKey");

        String auth = email + ":" + apiToken;
        String authHeader = "Basic " +
                Base64.getEncoder().encodeToString(auth.getBytes());

        Request request = new Request.Builder()
                .url(baseUrl + "/rest/api/3/issue/" + jiraKey)
                .addHeader("Authorization", authHeader)
                .addHeader("Accept", "application/json")
                .build();

        try (Response response = client.newCall(request).execute()) {

            if (!response.isSuccessful()) {
                throw new RuntimeException(
                        "Jira API error (" + response.code() + "): " +
                                response.body().string());
            }

            String body = response.body().string();

            // Parse JSON
            JsonNode root = mapper.readTree(body);
            JsonNode fields = root.get("fields");

            String summary = fields.get("summary").asText();
            String description = fields.get("description") != null
                    ? fields.get("description").toString()
                    : "No description";

            String jiraStory = """
                    Jira Issue: %s

                    Summary:
                    %s

                    Description:
                    %s
                    """.formatted(jiraKey, summary, description);

            //  This is what downstream agents should use
            state.put("jiraStory", jiraStory);

            // Optional: keep raw JSON for debugging
            state.put("jiraRaw", body);

            System.out.println("jiraStory =" + jiraStory);
            System.out.println("jiraRaw =" + body);
        }

        return state;
    }
}
