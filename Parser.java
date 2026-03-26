import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class Parser {
    private final List<String> commands;
    private int index = -1;
    private String current;

    public Parser(Path file) throws IOException {
        try (Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
            this.commands = lines
                    .map(Parser::cleanLine)
                    .filter(s -> !s.isEmpty())
                    .collect(Collectors.toList());
        }
    }

    public boolean hasMoreCommands() {
        return index + 1 < commands.size();
    }

    public void advance() {
        index++;
        current = commands.get(index);
    }

    public CommandType commandType() {
        String op = parts()[0];
        switch (op) {
            case "push":
                return CommandType.C_PUSH;
            case "pop":
                return CommandType.C_POP;
            case "label":
                return CommandType.C_LABEL;
            case "goto":
                return CommandType.C_GOTO;
            case "if-goto":
                return CommandType.C_IF;
            case "function":
                return CommandType.C_FUNCTION;
            case "call":
                return CommandType.C_CALL;
            case "return":
                return CommandType.C_RETURN;
            default:
                return CommandType.C_ARITHMETIC;
        }
    }

    public String arg1() {
        CommandType type = commandType();
        if (type == CommandType.C_ARITHMETIC) {
            return parts()[0];
        }
        if (type == CommandType.C_RETURN) {
            throw new IllegalStateException("return has no arg1");
        }
        return parts()[1];
    }

    public int arg2() {
        CommandType type = commandType();
        if (type != CommandType.C_PUSH && type != CommandType.C_POP
                && type != CommandType.C_FUNCTION && type != CommandType.C_CALL) {
            throw new IllegalStateException("command has no arg2: " + current);
        }
        return Integer.parseInt(parts()[2]);
    }

    private String[] parts() {
        return current.split("\\s+");
    }

    private static String cleanLine(String line) {
        int comment = line.indexOf("//");
        if (comment >= 0) {
            line = line.substring(0, comment);
        }
        return line.trim();
    }
}
