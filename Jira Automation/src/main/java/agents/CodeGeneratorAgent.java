package agents;

import com.fasterxml.jackson.databind.ObjectMapper;
import graph.AgentNode;
import graph.AgentState;
import llm.OpenAIChatResponse;
import llm.OpenAIClient;
import model.TestPlan;

public class CodeGeneratorAgent implements AgentNode {

    private final OpenAIClient llm;
    private final ObjectMapper mapper = new ObjectMapper();

    public CodeGeneratorAgent(OpenAIClient llm) {
        this.llm = llm;
    }

    @Override
    public AgentState execute(AgentState state) throws Exception {

        // Read inputs
        TestPlan testPlan = state.get("testPlan");
        String repoContext = state.get("repoContext");

        if (testPlan == null) {
            throw new IllegalStateException("testPlan is null");
        }

        if (repoContext == null || repoContext.isBlank()) {
            throw new IllegalStateException("repoContext is null or empty");
        }

        // Build generation prompt
        String prompt = buildPrompt(testPlan, repoContext);

        // Call LLM
        String rawResponse = llm.chat(prompt);

        // Parse OpenAI ChatCompletion envelope
        OpenAIChatResponse chat = mapper.readValue(rawResponse, OpenAIChatResponse.class);

        if (chat.choices == null || chat.choices.isEmpty()) {
            throw new RuntimeException("LLM returned no choices");
        }

        String content = chat.choices.get(0).message.content;

        if (content == null || content.isBlank()) {
            throw new RuntimeException("LLM returned empty content");
        }

        // Extract PURE Java code
        String javaCode = extractJavaCode(content);

        // DEBUG (optional – keep until stable)
        System.out.println("===== GENERATED JAVA =====");
        System.out.println(javaCode);

        // Store ONLY Java source
        state.put("generatedTest", javaCode);

        return state;
    }

    // ------------------------------------------------
    // Prompt builder
    // ------------------------------------------------

    private String buildPrompt(TestPlan testPlan, String repoContext) {

        StringBuilder plan = new StringBuilder();

        for (TestPlan.TestCase test : testPlan.tests) {
            plan.append("Test: ").append(test.name).append("\n");
            for (String step : test.steps) {
                plan.append(" - ").append(step).append("\n");
            }
        }

        return """
                You are a senior Selenium automation engineer.

                STRICT RULES:
                - Output ONLY Java code
                - NO markdown
                - NO explanation
                - NO backticks
                - Use JUnit 5
                - Use Page Object Model
                - Use ONLY methods present in the repository context
                - Do NOT create new page methods
                - Do NOT hardcode driver paths
                - Assume BaseTest manages WebDriver
                - If the test extends BaseTest:
                - DO NOT instantiate WebDriver
                - DO NOT call driver.quit()
                - Use the inherited driver only
                - Use ONLY methods present in the repository context
                - ALWAYS include correct import statements for all non-java.lang classes
                - Use the package information from repository context


                Test Plan:
                %s

                Repository Context:
                %s
                """.formatted(plan, repoContext);
    }

    // ------------------------------------------------
    // Java extraction logic (CRITICAL)
    // ------------------------------------------------

    private String extractJavaCode(String text) {

        if (text == null)
            return "";

        text = text.trim();

        // Handle ```java fenced blocks
        if (text.startsWith("```")) {
            int start = text.indexOf("```");
            int end = text.lastIndexOf("```");

            if (start >= 0 && end > start) {
                String block = text.substring(start + 3, end).trim();

                // remove "java" language hint
                if (block.startsWith("java")) {
                    block = block.substring(4).trim();
                }
                return block;
            }
        }

        // Fallback: strip anything before real Java
        int idx = findJavaStart(text);
        return idx >= 0 ? text.substring(idx).trim() : text;
    }

    private int findJavaStart(String text) {
        int p = text.indexOf("package ");
        int i = text.indexOf("import ");
        int c = text.indexOf("public class");

        int idx = Integer.MAX_VALUE;

        if (p >= 0)
            idx = Math.min(idx, p);
        if (i >= 0)
            idx = Math.min(idx, i);
        if (c >= 0)
            idx = Math.min(idx, c);

        return idx == Integer.MAX_VALUE ? -1 : idx;
    }
}
