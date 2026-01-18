package cli;

import agents.*;
import graph.*;
import llm.OpenAIClient;

public class AgentRunner {

    public static void main(String[] args) throws Exception {

        if (args.length == 0) {
            throw new IllegalArgumentException("Please provide Jira issue key."+ args[0]);
        }

        String jiraKey = args[0];

        AgentState state = new AgentState();
        state.put("jiraKey", jiraKey);

        OpenAIClient llm = new OpenAIClient();

        StateGraph graph = new StateGraph();
        graph.addNode("jira", new JiraReaderAgent());
        graph.addNode("planner", new TestPlannerAgent(llm));
        graph.addNode("symbols", new RepoSymbolIndexerAgent());
        graph.addNode("selector", new SemanticSelectorAgent(llm));
        graph.addNode("loader", new ContextLoaderAgent());
        graph.addNode("generator", new CodeGeneratorAgent(llm));
        graph.addNode("validator", new ValidationAgent());

        graph.run(state);
        System.out.println((String) state.get("generatedTest"));

    }
}
