package llm;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;


 //DTO to parse OpenAI chat completion responses
@JsonIgnoreProperties(ignoreUnknown = true)
public class OpenAIChatResponse {

    public List<Choice> choices;

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Choice {
        public Message message;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Message {
        public String content;
    }
}
