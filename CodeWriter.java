import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class CodeWriter implements AutoCloseable {
    private final BufferedWriter out;
    private final boolean directoryMode;
    private int autoLabelNum = 0;
    private String fileName = "";
    private String currentFunction = "";

    public CodeWriter(Path outputFile, boolean directoryMode) throws IOException {
        this.out = Files.newBufferedWriter(outputFile, StandardCharsets.UTF_8);
        this.directoryMode = directoryMode;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public void writeSingleFileHeader() throws IOException {
        writeLine("/// " + fileName + ".asm ///");
    }

    public void writeBootstrap() throws IOException {
        writeLine("// bootstrap");
        writeLine("@256");
        writeLine("D=A");
        writeLine("@SP");
        writeLine("M=D");
        writeCallInternal("Sys.init", 0, "RETURNbootstrap");
    }

    public void writeArithmetic(String command) throws IOException {
        writeLine("// " + command);
        switch (command) {
            case "add":
                writeBinary("+");
                break;
            case "sub":
                writeBinary("-");
                break;
            case "and":
                writeBinary("&");
                break;
            case "or":
                writeBinary("|");
                break;
            case "neg":
                writeUnary("-");
                break;
            case "not":
                writeUnary("!");
                break;
            case "eq":
                writeConditional("JEQ");
                break;
            case "gt":
                writeConditional("JGT");
                break;
            case "lt":
                writeConditional("JLT");
                break;
            default:
                throw new IllegalArgumentException("Unknown arithmetic command: " + command);
        }
    }

    public void writePushPop(CommandType type, String segment, int index) throws IOException {
        writeLine("// " + (type == CommandType.C_PUSH ? "push " : "pop ") + segment + " " + index);
        if (type == CommandType.C_PUSH) {
            writePush(segment, index);
        } else {
            writePop(segment, index);
        }
    }

    public void writeLabel(String label) throws IOException {
        writeLine("// label " + label);
        writeLine("(" + scopedLabel(label) + ")");
    }

    public void writeGoto(String label) throws IOException {
        writeLine("// goto " + label);
        writeLine("@" + scopedLabel(label));
        writeLine("0;JMP");
    }

    public void writeIf(String label) throws IOException {
        writeLine("// if-goto " + label);
        popD();
        writeLine("@" + scopedLabel(label));
        writeLine("D;JNE");
    }

    public void writeFunction(String functionName, int numLocals) throws IOException {
        currentFunction = functionName;
        writeLine("// function " + functionName + " " + numLocals);
        writeLine("(" + functionName + ")");
        for (int i = 0; i < numLocals; i++) {
            writePush("constant", 0);
        }
    }

    public void writeCall(String functionName, int numArgs) throws IOException {
        String returnLabel = functionName + autoLabelNum + "$RETURN";
        autoLabelNum++;
        writeLine("// call " + functionName + " " + numArgs);
        writeCallInternal(functionName, numArgs, returnLabel);
    }

    public void writeReturn() throws IOException {
        writeLine("// return");
        writeLine("@LCL");
        writeLine("D=M");
        writeLine("@R15");
        writeLine("M=D");

        writeLine("@5");
        writeLine("A=D-A");
        writeLine("D=M");
        writeLine("@R14");
        writeLine("M=D");

        popD();
        writeLine("@ARG");
        writeLine("A=M");
        writeLine("M=D");

        writeLine("@ARG");
        writeLine("D=M+1");
        writeLine("@SP");
        writeLine("M=D");

        restoreFromFrame("THAT");
        restoreFromFrame("THIS");
        restoreFromFrame("ARG");
        restoreFromFrame("LCL");

        writeLine("@R14");
        writeLine("A=M");
        writeLine("0;JMP");
    }

    private void writeUnary(String operator) throws IOException {
        writeLine("@SP");
        writeLine("A=M-1");
        writeLine("M=" + operator + "M");
    }

    private void writeBinary(String operator) throws IOException {
        popD();
        writeLine("@SP");
        writeLine("A=M-1");
        writeLine("M=M" + operator + "D");
    }

    private void writeConditional(String jump) throws IOException {
        String trueLabel = comparisonLabel();
        popD();
        writeLine("@SP");
        writeLine("A=M-1");
        writeLine("D=M-D");
        writeLine("M=-1");
        writeLine("@" + trueLabel);
        writeLine("D;" + jump);
        writeLine("@SP");
        writeLine("A=M-1");
        writeLine("M=0");
        writeLine("(" + trueLabel + ")");
    }

    private String comparisonLabel() {
        String prefix = directoryMode ? "ALabel_" + fileName : "ALabel_";
        String label = prefix + autoLabelNum;
        autoLabelNum++;
        return label;
    }

    private void writePush(String segment, int index) throws IOException {
        switch (segment) {
            case "constant":
                writeLine("@" + index);
                writeLine("D=A");
                pushD();
                return;
            case "static":
                writeLine("@" + fileName + "." + index);
                writeLine("D=M");
                pushD();
                return;
            case "temp":
                writeLine("@" + (5 + index));
                writeLine("D=M");
                pushD();
                return;
            case "pointer":
                writeLine(index == 0 ? "@THIS" : "@THAT");
                writeLine("D=M");
                pushD();
                return;
            case "local":
                pushFromPointer("LCL", index);
                return;
            case "argument":
                pushFromPointer("ARG", index);
                return;
            case "this":
                pushFromPointer("THIS", index);
                return;
            case "that":
                pushFromPointer("THAT", index);
                return;
            default:
                throw new IllegalArgumentException("Invalid segment: " + segment);
        }
    }

    private void writePop(String segment, int index) throws IOException {
        if ("constant".equals(segment)) {
            throw new IllegalArgumentException("cannot pop into constant");
        }
        switch (segment) {
            case "static":
                popD();
                writeLine("@" + fileName + "." + index);
                writeLine("M=D");
                return;
            case "temp":
                popD();
                writeLine("@" + (5 + index));
                writeLine("M=D");
                return;
            case "pointer":
                popD();
                writeLine(index == 0 ? "@THIS" : "@THAT");
                writeLine("M=D");
                return;
            case "local":
                popToPointer("LCL", index);
                return;
            case "argument":
                popToPointer("ARG", index);
                return;
            case "this":
                popToPointer("THIS", index);
                return;
            case "that":
                popToPointer("THAT", index);
                return;
            default:
                throw new IllegalArgumentException("Invalid segment: " + segment);
        }
    }

    private void pushFromPointer(String base, int index) throws IOException {
        writeLine("@" + index);
        writeLine("D=A");
        writeLine("@" + base);
        writeLine("A=M+D");
        writeLine("D=M");
        pushD();
    }

    private void popToPointer(String base, int index) throws IOException {
        writeLine("@" + index);
        writeLine("D=A");
        writeLine("@" + base);
        writeLine("D=M+D");
        writeLine("@R13");
        writeLine("M=D");
        popD();
        writeLine("@R13");
        writeLine("A=M");
        writeLine("M=D");
    }

    private void writeCallInternal(String functionName, int numArgs, String returnLabel) throws IOException {
        writeLine("@" + returnLabel);
        writeLine("D=A");
        pushD();

        writeLine("@LCL");
        writeLine("D=M");
        pushD();

        writeLine("@ARG");
        writeLine("D=M");
        pushD();

        writeLine("@THIS");
        writeLine("D=M");
        pushD();

        writeLine("@THAT");
        writeLine("D=M");
        pushD();

        writeLine("@SP");
        writeLine("D=M");
        writeLine("@5");
        writeLine("D=D-A");
        writeLine("@" + numArgs);
        writeLine("D=D-A");
        writeLine("@ARG");
        writeLine("M=D");

        writeLine("@SP");
        writeLine("D=M");
        writeLine("@LCL");
        writeLine("M=D");

        writeLine("@" + functionName);
        writeLine("0;JMP");
        writeLine("(" + returnLabel + ")");
    }

    private void restoreFromFrame(String segment) throws IOException {
        writeLine("@R15");
        writeLine("D=M-1");
        writeLine("AM=D");
        writeLine("D=M");
        writeLine("@" + segment);
        writeLine("M=D");
    }

    private String scopedLabel(String label) {
        if (currentFunction == null || currentFunction.isEmpty()) {
            return label;
        }
        return currentFunction + "$" + label;
    }

    private void popD() throws IOException {
        writeLine("@SP");
        writeLine("AM=M-1");
        writeLine("D=M");
    }

    private void pushD() throws IOException {
        writeLine("@SP");
        writeLine("A=M");
        writeLine("M=D");
        writeLine("@SP");
        writeLine("M=M+1");
    }

    private void writeLine(String line) throws IOException {
        out.write(line);
        out.newLine();
    }

    @Override
    public void close() throws IOException {
        out.close();
    }
}
