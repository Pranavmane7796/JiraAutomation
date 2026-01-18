package model;

import java.util.List;

public class JavaSymbol {

    public String className;
    public String packageName;
    public String filePath;

    public List<JavaMethod> methods;

    public static class JavaMethod {
        public String name;
        public String returnType;
        public List<String> parameters;
        public String visibility; // public / private / protected
    }
}
