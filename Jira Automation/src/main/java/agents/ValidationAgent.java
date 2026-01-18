package agents;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.javaparser.StaticJavaParser;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.expr.MethodCallExpr;
import graph.AgentNode;
import graph.AgentState;
import model.JavaSymbol;

import java.util.*;
import java.util.stream.Collectors;

public class ValidationAgent implements AgentNode {

    @Override
    public AgentState execute(AgentState state) throws Exception {

        // Load symbol table
        String symbolsJson = state.get("repoSymbols");
        ObjectMapper mapper = new ObjectMapper();

        List<JavaSymbol> symbols = Arrays.asList(mapper.readValue(symbolsJson, JavaSymbol[].class));

        // Build allowed-method index
        // methodName -> allowed (public/protected) ?
        Map<String, Boolean> allowedMethods = new HashMap<>();

        for (JavaSymbol sym : symbols) {
            for (JavaSymbol.JavaMethod m : sym.methods) {

                boolean allowed = "public".equals(m.visibility) ||
                        "protected".equals(m.visibility);

                allowedMethods.put(m.name, allowed);
            }
        }

        // Parse generated test code
        String generatedTest = state.get("generatedTest");
        CompilationUnit cu = StaticJavaParser.parse(generatedTest);

        List<MethodCallExpr> methodCalls = cu.findAll(MethodCallExpr.class);

        // Validate every method call
        List<String> errors = new ArrayList<>();

        for (MethodCallExpr call : methodCalls) {

            String methodName = call.getNameAsString();

            // Ignore standard Java / JUnit calls
            if (isIgnoredMethod(methodName)) {
                continue;
            }

            // Method does not exist anywhere
            if (!allowedMethods.containsKey(methodName)) {
                errors.add(" Unknown method used: " + methodName + "()");
                continue;
            }

            // Method exists but is not accessible
            if (!allowedMethods.get(methodName)) {
                errors.add(" Non-public method used: " + methodName + "()");
            }
        }

        // Fail fast if invalid
        if (!errors.isEmpty()) {
            throw new RuntimeException(
                    "Validation failed:\n" +
                            errors.stream().collect(Collectors.joining("\n")));
        }

        // Validation passed
        return state;
    }

    /*
     * Ignore framework / language methods
     */
    private boolean isIgnoredMethod(String name) {
        return Set.of(
                "assertTrue",
                "assertFalse",
                "assertEquals",
                "assertNotNull",
                "get",
                "quit",
                "findElement",
                "sendKeys",
                "click",
                "size",
                "toString").contains(name);
    }
}
