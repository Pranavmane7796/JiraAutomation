package graph;

import java.util.LinkedHashMap;
import java.util.Map;

public class StateGraph {

    private final Map<String, AgentNode> nodes = new LinkedHashMap<>();

    public void addNode(String name, AgentNode node) {
        nodes.put(name, node);
    }

    public void run(AgentState state) throws Exception {
        for (AgentNode node : nodes.values()) {
            node.execute(state);
        }
    }
}
