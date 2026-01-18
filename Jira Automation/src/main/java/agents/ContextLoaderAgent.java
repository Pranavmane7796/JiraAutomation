package agents;

import com.fasterxml.jackson.databind.ObjectMapper;
import graph.AgentNode;
import graph.AgentState;
import model.JavaSymbol;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class ContextLoaderAgent implements AgentNode {

    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    public AgentState execute(AgentState state) throws Exception {

        // Read inputs
        Map<String, Set<String>> selectedSymbols = state.get("selectedSymbols");

        if (selectedSymbols == null || selectedSymbols.isEmpty()) {
            throw new IllegalStateException(
                    "ContextLoaderAgent: selectedSymbols is empty");
        }

        String symbolsJson = state.get("repoSymbols");

        List<JavaSymbol> symbols = Arrays.asList(mapper.readValue(symbolsJson, JavaSymbol[].class));

        //  Map class → file path
        Map<String, String> classToFile = new HashMap<>();

        for (JavaSymbol sym : symbols) {
            classToFile.put(sym.className, sym.filePath);
        }

        //  Load only required files
        StringBuilder context = new StringBuilder();

        for (String className : selectedSymbols.keySet()) {

            String filePath = classToFile.get(className);

            if (filePath == null) {
                throw new RuntimeException(
                        "No source file found for class: " + className);
            }

            Path path = Path.of(filePath);

            context.append("\n===== ")
                    .append(className)
                    .append(" =====\n")
                    .append(Files.readString(path))
                    .append("\n");
        }

        // Save merged context
        state.put("repoContext", context.toString());

        System.out.println(
                "ContextLoaderAgent loaded " + selectedSymbols.size() + " classes");

        return state;
    }
}
