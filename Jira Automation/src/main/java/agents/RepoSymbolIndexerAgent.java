package agents;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.javaparser.StaticJavaParser;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.*;
import graph.AgentNode;
import graph.AgentState;
import model.JavaSymbol;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class RepoSymbolIndexerAgent implements AgentNode {

    private static final Path CACHE = Path.of("repo-symbols.json");

    @Override
    public AgentState execute(AgentState state) throws Exception {

        if (Files.exists(CACHE)) {
            state.put("repoSymbols", Files.readString(CACHE));
            return state;
        }

        List<JavaSymbol> symbols = new ArrayList<>();

        Files.walk(Path.of("repo"))
                .filter(p -> p.toString().endsWith(".java"))
                .forEach(p -> {
                    try {
                        CompilationUnit cu = StaticJavaParser.parse(p);

                        String pkg = cu.getPackageDeclaration()
                                .map(pd -> pd.getNameAsString())
                                .orElse("");

                        for (ClassOrInterfaceDeclaration cls : cu.findAll(ClassOrInterfaceDeclaration.class)) {

                            JavaSymbol symbol = new JavaSymbol();
                            symbol.className = cls.getNameAsString();
                            symbol.packageName = pkg;
                            symbol.filePath = p.toString();
                            symbol.methods = new ArrayList<>();

                            for (MethodDeclaration m : cls.getMethods()) {
                                JavaSymbol.JavaMethod jm = new JavaSymbol.JavaMethod();
                                jm.name = m.getNameAsString();
                                jm.returnType = m.getType().asString();
                                jm.parameters = m.getParameters()
                                        .stream()
                                        .map(p2 -> p2.getType() + " " + p2.getName())
                                        .toList();

                                if (m.isPublic())
                                    jm.visibility = "public";
                                else if (m.isProtected())
                                    jm.visibility = "protected";
                                else if (m.isPrivate())
                                    jm.visibility = "private";
                                else
                                    jm.visibility = "package-private";

                                symbol.methods.add(jm);
                            }

                            symbols.add(symbol);
                        }
                    } catch (Exception ignored) {
                    }
                });

        ObjectMapper mapper = new ObjectMapper();
        String json = mapper.writerWithDefaultPrettyPrinter()
                .writeValueAsString(symbols);

        Files.writeString(CACHE, json);
        state.put("repoSymbols", json);
        return state;
    }
}
