package agents;

import com.fasterxml.jackson.databind.ObjectMapper;
import graph.AgentNode;
import graph.AgentState;
import llm.OpenAIClient;
import model.JavaSymbol;
import model.TestPlan;

import java.util.*;
import java.util.stream.Collectors;

public class SemanticSelectorAgent implements AgentNode {

    private final ObjectMapper mapper = new ObjectMapper();
    private final OpenAIClient llm;

    public SemanticSelectorAgent(OpenAIClient llm) {
        this.llm = llm;
    }

    @Override
    public AgentState execute(AgentState state) throws Exception {

        TestPlan testPlan = state.get("testPlan");
        String symbolsJson = state.get("repoSymbols");

        if (testPlan == null) {
            throw new IllegalStateException("TestPlan is null. Planner did not run.");
        }

        List<JavaSymbol> symbols = Arrays.asList(mapper.readValue(symbolsJson, JavaSymbol[].class));

        // Attempt deterministic selection
        Map<String, Set<String>> selected = keywordSelect(testPlan, symbols);

        // Fallback to LLM if nothing useful found
        if (selected.isEmpty()) {
            selected = llmSelect(testPlan, symbols);
        }

        if (selected.isEmpty()) {
            throw new RuntimeException(
                    "SemanticSelectorAgent: No symbols selected (even after LLM fallback)");
        }

        state.put("selectedSymbols", selected);
        System.out.println("Selected Symbols = " + selected);
        return state;
    }

    // ------------------------------------------------------
    // Deterministic keyword-based selector
    // ------------------------------------------------------

    private Map<String, Set<String>> keywordSelect(
            TestPlan plan, List<JavaSymbol> symbols) {

        Set<String> keywords = extractKeywords(plan);

        Map<String, Set<String>> selected = new LinkedHashMap<>();

        for (JavaSymbol symbol : symbols) {
            for (JavaSymbol.JavaMethod method : symbol.methods) {

                if (!isAccessible(method))
                    continue;

                String signature = (symbol.className + " " + method.name).toLowerCase();

                if (matchesAnyKeyword(signature, keywords)) {
                    selected
                            .computeIfAbsent(symbol.className, k -> new LinkedHashSet<>())
                            .add(method.name);
                }
            }
        }

        return selected;
    }

    // ------------------------------------------------------
    // LLM-based semantic selector (fallback)
    // ------------------------------------------------------

    private Map<String, Set<String>> llmSelect(
            TestPlan plan, List<JavaSymbol> symbols) throws Exception {

        String prompt = buildPrompt(plan, symbols);
        String response = llm.chat(prompt);

        // Expect strict JSON:
        // { "ClassName": ["method1", "method2"] }
        Map<String, List<String>> raw = mapper.readValue(extractJson(response), Map.class);

        // Validate against symbol table
        return validateSelection(raw, symbols);
    }

    // ------------------------------------------------------
    // Validation (NO hallucinations allowed)
    // ------------------------------------------------------

    private Map<String, Set<String>> validateSelection(
            Map<String, List<String>> raw,
            List<JavaSymbol> symbols) {

        Map<String, Set<String>> validated = new LinkedHashMap<>();

        Map<String, Set<String>> truth = new HashMap<>();

        for (JavaSymbol sym : symbols) {
            truth.put(
                    sym.className,
                    sym.methods.stream()
                            .filter(this::isAccessible)
                            .map(m -> m.name)
                            .collect(Collectors.toSet()));
        }

        for (String cls : raw.keySet()) {
            if (!truth.containsKey(cls))
                continue;

            for (String method : raw.get(cls)) {
                if (truth.get(cls).contains(method)) {
                    validated
                            .computeIfAbsent(cls, k -> new LinkedHashSet<>())
                            .add(method);
                }
            }
        }

        return validated;
    }

    // ------------------------------------------------------
    // Helpers
    // ------------------------------------------------------

    private boolean isAccessible(JavaSymbol.JavaMethod method) {
        return "public".equals(method.visibility) ||
                "protected".equals(method.visibility);
    }

    private boolean matchesAnyKeyword(String text, Set<String> keywords) {
        for (String k : keywords) {
            if (text.contains(k))
                return true;
        }
        return false;
    }

    private Set<String> extractKeywords(TestPlan plan) {

        Set<String> keywords = new HashSet<>();

        for (TestPlan.TestCase test : plan.tests) {
            for (String step : test.steps) {
                String normalized = step.toLowerCase()
                        .replaceAll("[^a-z ]", "");
                keywords.addAll(Arrays.asList(normalized.split("\\s+")));
            }
        }

        keywords.removeAll(Set.of(
                "the", "a", "an", "to", "and", "is", "are", "be", "with"));

        return keywords;
    }

    private String buildPrompt(TestPlan plan, List<JavaSymbol> symbols) {

        String symbolSummary = symbols.stream()
                .map(s -> s.className + ": " +
                        s.methods.stream()
                                .filter(this::isAccessible)
                                .map(m -> m.name)
                                .collect(Collectors.joining(", ")))
                .collect(Collectors.joining("\n"));

        return """
                You are selecting Java page-object methods for test automation.

                Rules:
                - Choose ONLY from the provided classes and methods
                - Do NOT invent names
                - Output STRICT JSON only
                - Format:
                  { "ClassName": ["method1", "method2"] }

                Test Plan:
                %s

                Available Classes and Methods:
                %s
                """.formatted(plan.tests, symbolSummary);
    }

    private String extractJson(String text) {
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        return text.substring(start, end + 1);
    }
}
