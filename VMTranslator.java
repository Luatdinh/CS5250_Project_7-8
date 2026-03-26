import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class VMTranslator {
    public static void main(String[] args) throws Exception {
        if (args.length != 1) {
            System.err.println("Usage: java VMTranslator <input .vm file or directory>");
            return;
        }

        Path input = Paths.get(args[0]);
        if (!Files.exists(input)) {
            throw new IOException("Input not found: " + input);
        }

        boolean directoryMode = Files.isDirectory(input);
        Path output = directoryMode
                ? input.resolve(input.getFileName().toString() + ".asm")
                : replaceExtension(input, ".asm");

        List<Path> vmFiles = collectVmFiles(input, directoryMode);
        try (CodeWriter writer = new CodeWriter(output, directoryMode)) {
            if (directoryMode) {
                writer.writeBootstrap();
            }
            for (Path vmFile : vmFiles) {
                String baseName = baseName(vmFile);
                writer.setFileName(baseName);
                if (!directoryMode) {
                    writer.writeSingleFileHeader();
                }
                translateFile(vmFile, writer);
            }
        }
    }

    private static void translateFile(Path vmFile, CodeWriter writer) throws IOException {
        Parser parser = new Parser(vmFile);
        while (parser.hasMoreCommands()) {
            parser.advance();
            CommandType type = parser.commandType();
            switch (type) {
                case C_ARITHMETIC:
                    writer.writeArithmetic(parser.arg1());
                    break;
                case C_PUSH:
                case C_POP:
                    writer.writePushPop(type, parser.arg1(), parser.arg2());
                    break;
                case C_LABEL:
                    writer.writeLabel(parser.arg1());
                    break;
                case C_GOTO:
                    writer.writeGoto(parser.arg1());
                    break;
                case C_IF:
                    writer.writeIf(parser.arg1());
                    break;
                case C_FUNCTION:
                    writer.writeFunction(parser.arg1(), parser.arg2());
                    break;
                case C_CALL:
                    writer.writeCall(parser.arg1(), parser.arg2());
                    break;
                case C_RETURN:
                    writer.writeReturn();
                    break;
                default:
                    throw new IllegalStateException("Unexpected command type: " + type);
            }
        }
    }

    private static List<Path> collectVmFiles(Path input, boolean directoryMode) throws IOException {
        List<Path> vmFiles = new ArrayList<>();
        if (directoryMode) {
            try (Stream<Path> stream = Files.walk(input)) {
                vmFiles = stream
                        .filter(p -> Files.isRegularFile(p) && p.toString().toLowerCase(Locale.ROOT).endsWith(".vm"))
                        .sorted(Comparator.comparing(Path::toString))
                        .collect(Collectors.toList());
            }
        } else {
            if (!input.toString().toLowerCase(Locale.ROOT).endsWith(".vm")) {
                throw new IOException("Single input must be a .vm file: " + input);
            }
            vmFiles.add(input);
        }
        if (vmFiles.isEmpty()) {
            throw new IOException("No .vm files found in: " + input);
        }
        return vmFiles;
    }

    private static Path replaceExtension(Path file, String newExt) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String newName = dot >= 0 ? name.substring(0, dot) + newExt : name + newExt;
        Path parent = file.getParent();
        return parent == null ? Paths.get(newName) : parent.resolve(newName);
    }

    private static String baseName(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(0, dot) : name;
    }
}
