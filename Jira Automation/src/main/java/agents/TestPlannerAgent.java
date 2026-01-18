package agents;

import com.fasterxml.jackson.databind.ObjectMapper;
import graph.AgentNode;
import graph.AgentState;
import llm.OpenAIClient;
import llm.OpenAIChatResponse;
import model.TestPlan;

public class TestPlannerAgent implements AgentNode {

    private final OpenAIClient llm;
    private final ObjectMapper mapper = new ObjectMapper();

    public TestPlannerAgent(OpenAIClient llm) {
        this.llm = llm;
    }

    @Override
    public AgentState execute(AgentState state) throws Exception {

        // 1️⃣ Read Jira story (must exist)
        String jiraStory = state.get("jiraStory");

        if (jiraStory == null || jiraStory.isBlank()) {
            throw new IllegalStateException(
                    "jiraStory is null or empty. JiraReaderAgent did not run.");
        }

        // 2️⃣ Build planner prompt
        String prompt = """
                You are an automation test planner.

                Convert the following Jira story into a STRICT JSON test plan.

                Rules:
                - Output ONLY valid JSON
                - No markdown
                - No explanation
                - MUST include non-empty 'tests' array
                - Follow this schema EXACTLY:

                {
                  "tests": [
                    {
                      "name": "string",
                      "intent": "positive | negative",
                      "steps": ["step1", "step2"]
                    }
                  ]
                }

                Jira Story:
                %s
                """.formatted(jiraStory);

        // 3️⃣ Call LLM
        String rawResponse = llm.chat(prompt);

        // 4️⃣ Parse OpenAI ChatCompletion envelope
        OpenAIChatResponse chat = mapper.readValue(rawResponse, OpenAIChatResponse.class);

        if (chat.choices == null || chat.choices.isEmpty()) {
            throw new RuntimeException("LLM returned no choices");
        }

        String content = chat.choices.get(0).message.content;

        if (content == null || content.isBlank()) {
            throw new RuntimeException("LLM returned empty message content");
        }

        // 5️⃣ Parse TestPlan from message.content
        TestPlan testPlan = mapper.readValue(content, TestPlan.class);

        // 6️⃣ Validate schema (CRITICAL)
        validateTestPlan(testPlan, content);

        // 7️⃣ Store typed object in AgentState
        state.put("testPlan", testPlan);

        System.out.println(
                "TestPlannerAgent created " + testPlan.tests.size() + " test(s)");

        return state;
    }

    // ------------------------------------------------------
    // Validation logic (prevents runtime explosions later)
    // ------------------------------------------------------

    private void validateTestPlan(TestPlan plan, String rawContent) {

        if (plan == null) {
            throw new RuntimeException("TestPlan is null");
        }

        if (plan.tests == null || plan.tests.isEmpty()) {
            throw new RuntimeException(
                    "Invalid TestPlan: 'tests' is null or empty.\nLLM content:\n"
                            + rawContent);
        }

        for (TestPlan.TestCase test : plan.tests) {

            if (test.name == null || test.name.isBlank()) {
                throw new RuntimeException("TestCase missing 'name'");
            }

            if (test.intent == null || test.intent.isBlank()) {
                throw new RuntimeException(
                        "TestCase '" + test.name + "' missing 'intent'");
            }

            if (test.steps == null || test.steps.isEmpty()) {
                throw new RuntimeException(
                        "TestCase '" + test.name + "' has no steps");
            }
        }
    }
}
