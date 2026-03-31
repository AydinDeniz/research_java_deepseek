import org.objectweb.asm.*;
import java.util.*;
import java.io.*;

// -------------------------
// Phase 1: Lexical Analysis
// -------------------------
class Lexer {
    private final String input;
    private int pos = 0;
    
    private static final Map<String, TokenType> KEYWORDS = Map.of(
        "print", TokenType.PRINT,
        "if", TokenType.IF,
        "else", TokenType.ELSE,
        "true", TokenType.BOOL,
        "false", TokenType.BOOL
    );

    public Lexer(String input) {
        this.input = input;
    }

    public List<Token> tokenize() {
        List<Token> tokens = new ArrayList<>();
        while (pos < input.length()) {
            char current = input.charAt(pos);
            if (Character.isWhitespace(current)) {
                pos++;
                continue;
            }
            
            if (current == '/' && peek() == '/') {
                while (pos < input.length() && input.charAt(pos) != '\n') pos++;
                continue;
            }

            if (Character.isLetter(current)) {
                tokens.add(readIdentifier());
            } else if (Character.isDigit(current)) {
                tokens.add(readNumber());
            } else if (current == '"') {
                tokens.add(readString());
            } else {
                tokens.add(readSymbol());
            }
        }
        return tokens;
    }

    private Token readIdentifier() {
        int start = pos;
        while (pos < input.length() && 
              (Character.isLetterOrDigit(input.charAt(pos)) || input.charAt(pos) == '_')) {
            pos++;
        }
        String value = input.substring(start, pos);
        TokenType type = KEYWORDS.getOrDefault(value, TokenType.IDENTIFIER);
        return new Token(type, value);
    }

    private Token readNumber() {
        int start = pos;
        while (pos < input.length() && Character.isDigit(input.charAt(pos))) pos++;
        return new Token(TokenType.NUMBER, input.substring(start, pos));
    }

    private Token readString() {
        pos++; // Skip opening "
        StringBuilder sb = new StringBuilder();
        while (pos < input.length() && input.charAt(pos) != '"') {
            sb.append(input.charAt(pos++));
        }
        pos++; // Skip closing "
        return new Token(TokenType.STRING, sb.toString());
    }

    private Token readSymbol() {
        TokenType type = switch(input.charAt(pos)) {
            case '=' -> TokenType.EQUAL;
            case '+' -> TokenType.PLUS;
            case '-' -> TokenType.MINUS;
            case '*' -> TokenType.MUL;
            case '/' -> TokenType.DIV;
            case '(' -> TokenType.LPAREN;
            case ')' -> TokenType.RPAREN;
            case '{' -> TokenType.LBRACE;
            case '}' -> TokenType.RBRACE;
            case ';' -> TokenType.SEMI;
            default -> throw new RuntimeException("Unexpected character: " + input.charAt(pos));
        };
        pos++;
        return new Token(type, Character.toString(input.charAt(pos-1)));
    }

    private char peek() {
        return pos < input.length()-1 ? input.charAt(pos+1) : 0;
    }
}

enum TokenType { 
    PRINT, IF, ELSE, BOOL, IDENTIFIER, NUMBER, STRING, 
    EQUAL, PLUS, MINUS, MUL, DIV, 
    LPAREN, RPAREN, LBRACE, RBRACE, SEMI 
}

record Token(TokenType type, String value) {}

// ---------------------
// Phase 2: Parsing & AST
// ---------------------
class Parser {
    private final List<Token> tokens;
    private int pos = 0;

    public Parser(List<Token> tokens) {
        this.tokens = tokens;
    }

    public Program parse() {
        List<Statement> statements = new ArrayList<>();
        while (!eof()) {
            statements.add(parseStatement());
        }
        return new Program(statements);
    }

    private Statement parseStatement() {
        if (match(TokenType.PRINT)) return parsePrint();
        if (match(TokenType.IF)) return parseIf();
        if (peek(TokenType.IDENTIFIER) && peekNext(TokenType.EQUAL)) 
            return parseAssignment();
        throw new RuntimeException("Unexpected token: " + current());
    }

    private Statement parsePrint() {
        consume(TokenType.LPAREN);
        Expression expr = parseExpression();
        consume(TokenType.RPAREN);
        consume(TokenType.SEMI);
        return new PrintStatement(expr);
    }

    private Statement parseIf() {
        consume(TokenType.LPAREN);
        Expression condition = parseExpression();
        consume(TokenType.RPAREN);
        Statement thenBranch = parseStatement();
        Statement elseBranch = match(TokenType.ELSE) ? parseStatement() : null;
        return new IfStatement(condition, thenBranch, elseBranch);
    }

    private Statement parseAssignment() {
        Token name = consume(TokenType.IDENTIFIER);
        consume(TokenType.EQUAL);
        Expression value = parseExpression();
        consume(TokenType.SEMI);
        return new Assignment(name.value(), value);
    }

    private Expression parseExpression() {
        return parseLogicalOr();
    }

    private Expression parseLogicalOr() {
        Expression expr = parseLogicalAnd();
        while (match(TokenType.OR)) {
            expr = new BinaryExpression(expr, parseLogicalAnd(), "||");
        }
        return expr;
    }

    private Expression parseLogicalAnd() {
        Expression expr = parseEquality();
        while (match(TokenType.AND)) {
            expr = new BinaryExpression(expr, parseEquality(), "&&");
        }
        return expr;
    }

    private Expression parseEquality() {
        Expression expr = parseAddSub();
        if (match(TokenType.EQUAL)) {
            return new BinaryExpression(expr, parseAddSub(), "==");
        }
        return expr;
    }

    private Expression parseAddSub() {
        Expression expr = parseMulDiv();
        while (true) {
            if (match(TokenType.PLUS)) {
                expr = new BinaryExpression(expr, parseMulDiv(), "+");
            } else if (match(TokenType.MINUS)) {
                expr = new BinaryExpression(expr, parseMulDiv(), "-");
            } else break;
        }
        return expr;
    }

    private Expression parseMulDiv() {
        Expression expr = parsePrimary();
        while (true) {
            if (match(TokenType.MUL)) {
                expr = new BinaryExpression(expr, parsePrimary(), "*");
            } else if (match(TokenType.DIV)) {
                expr = new BinaryExpression(expr, parsePrimary(), "/");
            } else break;
        }
        return expr;
    }

    private Expression parsePrimary() {
        if (match(TokenType.NUMBER)) return new Literal(Double.parseDouble(current().value()));
        if (match(TokenType.STRING)) return new Literal(current().value());
        if (match(TokenType.BOOL)) return new Literal(Boolean.parseBoolean(current().value()));
        if (match(TokenType.IDENTIFIER)) return new Variable(current().value());
        if (match(TokenType.LPAREN)) {
            Expression expr = parseExpression();
            consume(TokenType.RPAREN);
            return expr;
        }
        throw new RuntimeException("Unexpected token: " + current());
    }

    // Helper methods for token matching
    private boolean match(TokenType type) { /* ... */ }
    private Token consume(TokenType type) { /* ... */ }
    private Token current() { return tokens.get(pos); }
    private boolean eof() { return pos >= tokens.size(); }
}

// AST Nodes
interface Statement {}
interface Expression {}

record Program(List<Statement> statements) {}
record PrintStatement(Expression expression) implements Statement {}
record IfStatement(Expression condition, Statement thenBranch, Statement elseBranch) implements Statement {}
record Assignment(String name, Expression value) implements Statement {}
record BinaryExpression(Expression left, Expression right, String operator) implements Expression {}
record Literal(Object value) implements Expression {}
record Variable(String name) implements Expression {}

// -------------------------
// Phase 3: Code Generation
// -------------------------
class Compiler {
    private final Program program;
    private final Map<String, Integer> variables = new HashMap<>();
    private int varIndex = 0;

    public Compiler(Program program) {
        this.program = program;
    }

    public byte[] compile() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "Main", null, "java/lang/Object", null);

        MethodVisitor main = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, 
            "main", "([Ljava/lang/String;)V", null, null);
        main.visitCode();

        for (Statement stmt : program.statements()) {
            compileStatement(stmt, main);
        }

        main.visitInsn(Opcodes.RETURN);
        main.visitMaxs(0, 0); // Automatic calculation
        main.visitEnd();

        cw.visitEnd();
        return cw.toByteArray();
    }

    private void compileStatement(Statement stmt, MethodVisitor mv) {
        if (stmt instanceof PrintStatement ps) {
            compileExpression(ps.expression(), mv);
            mv.visitFieldInsn(Opcodes.GETSTATIC, "java/lang/System", "out", "Ljava/io/PrintStream;");
            mv.visitInsn(Opcodes.SWAP);
            mv.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/io/PrintStream", "println", "(Ljava/lang/Object;)V", false);
        } else if (stmt instanceof Assignment a) {
            compileExpression(a.value(), mv);
            int index = variables.computeIfAbsent(a.name(), k -> varIndex++);
            mv.visitVarInsn(Opcodes.ASTORE, index);
        } else if (stmt instanceof IfStatement is) {
            Label elseLabel = new Label();
            Label endLabel = new Label();
            
            compileExpression(is.condition(), mv);
            mv.visitJumpInsn(Opcodes.IFEQ, elseLabel);
            
            compileStatement(is.thenBranch(), mv);
            mv.visitJumpInsn(Opcodes.GOTO, endLabel);
            
            mv.visitLabel(elseLabel);
            if (is.elseBranch() != null) {
                compileStatement(is.elseBranch(), mv);
            }
            mv.visitLabel(endLabel);
        }
    }

    private void compileExpression(Expression expr, MethodVisitor mv) {
        if (expr instanceof Literal l) {
            if (l.value() instanceof Double) {
                mv.visitLdcInsn(l.value());
            } else if (l.value() instanceof String) {
                mv.visitLdcInsn(l.value());
            } else if (l.value() instanceof Boolean) {
                mv.visitInsn((Boolean) l.value() ? Opcodes.ICONST_1 : Opcodes.ICONST_0);
            }
        } else if (expr instanceof Variable v) {
            int index = variables.get(v.name());
            mv.visitVarInsn(Opcodes.ALOAD, index);
        } else if (expr instanceof BinaryExpression be) {
            compileExpression(be.left(), mv);
            compileExpression(be.right(), mv);
            switch (be.operator()) {
                case "+" -> mv.visitInsn(Opcodes.DADD);
                case "-" -> mv.visitInsn(Opcodes.DSUB);
                case "*" -> mv.visitInsn(Opcodes.DMUL);
                case "/" -> mv.visitInsn(Opcodes.DDIV);
                case "==" -> {
                    mv.visitInsn(Opcodes.DCMPL);
                    mv.visitJumpInsn(Opcodes.IFEQ, new Label());
                }
            }
        }
    }
}

// -------------------------
// Usage Example
// -------------------------
public class MiniLangCompiler {
    public static void main(String[] args) throws IOException {
        String code = """
            x = 10 + 5;
            if (x > 12) {
                print("Result: " + x);
            }
            """;

        // Compilation pipeline
        Lexer lexer = new Lexer(code);
        List<Token> tokens = lexer.tokenize();
        
        Parser parser = new Parser(tokens);
        Program program = parser.parse();
        
        Compiler compiler = new Compiler(program);
        byte[] bytecode = compiler.compile();
        
        // Save to class file
        try (FileOutputStream fos = new FileOutputStream("Main.class")) {
            fos.write(bytecode);
        }
    }
}