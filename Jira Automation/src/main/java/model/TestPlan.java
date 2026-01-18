package model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class TestPlan {

    public List<TestCase> tests;

    public static class TestCase {
        public String name;
        public String intent;
        public List<String> steps;
    }
}
