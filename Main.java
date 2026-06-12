import Lexer.Lexer;
import Lexer.Token;
import Optimizer.AstOptimizer;
import Optimizer.AstPrinter;
import Parser.Parser;
import Interpreter.TreeInterpreter;
import Parser.Ast.Statement;
import Semantic.SemanticAnalyzer;

import java.util.ArrayList;
import java.util.List;

public class Main {
    public static void main(String[] args) {
        testProgram("""
            var x = 10;
            print x + 5;
            """);

        testProgram("""
            var x = 1;
            var y = 2;
            if (x < y) {
                print x;
            } else {
                print y;
            }
            """);

        testProgram("""
            var x = 0;
            while (x < 3) {
                x = x + 1;
                print x;
            }
            """);

        testProgram("""
            var a = 1;
            var b = 2;
            a = b = 5;
            print a;
            """);

        testProgram("""
            function greet() {
                print 42;
            }
            greet();
            """);

        testProgram("""
            function add(a, b) {
                return a + b;
            }
            print add(10, 32);
            var x = add(1, 2);
            print x;
            """);

        testProgram("""
            function double(n) {
                return n + n;
            }
            print double(7);
            """);

        testProgram("""
            var x = 2 + 3;
            print x;
            """);

        testProgram("""
            if (1 == 2) {
                print 100;
            } else {
                print 200;
            }
            """);

        testProgram("""
            if (5 > 3) {
                print 1;
            }
            while (1 == 0) {
                print 999;
            }
            print 2 + 2;
            """);

        testProgram("""
            var n = 10;
            print n;
            """);

        testProgram("""
            var x = 7;
            print x * 1 + 0;
            """);

        testProgram("""
            function f() {
                return 1;
                print 999;
            }
            print f();
            """);

        testBadProgram("""
            var x = ;
            """);

        testBadProgram("""
            if (x < 5 {
                print x;
            }
            """);

        testBadProgram("""
            print unknown();
            """);

        testBadProgram("""
            function f(x) {
                return x;
            }
            print f(1, 2);
            """);

        testProgram("""
            var a = [10, 20, 30];
            print a[0];
            print a[1];
            """);

        testProgram("""
            var nums = [1, 2, 3];
            nums[1] = 99;
            print nums[0];
            print nums[1];
            print nums[2];
            """);

        testProgram("""
            var empty = [];
            print 0;
            """);

        testBadProgram("""
            var x = 10;
            print x[0];
            """);
    }

    private static void testProgram(String source) {
        System.out.println("====================================");
        System.out.println("SOURCE:");
        System.out.println(source);

        try {
            Lexer lexer = new Lexer(source);
            List<Token> tokens = new ArrayList<>();

            for (Token token : lexer.tokenize()) {
                tokens.add(token);
            }

            System.out.println("TOKENS:");
            for (Token token : tokens) {
                System.out.println(token);
            }

            Parser parser = new Parser(tokens);
            List<Statement> statements = parser.parse();

            System.out.println("PARSE OK");
            System.out.println("Statements count = " + statements.size());

            for (int i = 0; i < statements.size(); i++) {
                System.out.println("Statement #" + i + ": " + statements.get(i).getClass().getSimpleName());
            }

            SemanticAnalyzer semantic = new SemanticAnalyzer();
            semantic.analyze(statements);
            if (!semantic.getWarnings().isEmpty()) {
                System.out.println("SEMANTIC WARNINGS:");
                for (String w : semantic.getWarnings()) {
                    System.out.println(w);
                }
            }
            if (semantic.getErrors().isEmpty()) {
                System.out.println("SEMANTIC OK");

                AstOptimizer optimizer = new AstOptimizer();
                List<Statement> optimized = optimizer.optimize(statements);
                if (!optimizer.getChanges().isEmpty()) {
                    System.out.println("OPTIMIZER CHANGES:");
                    for (String change : optimizer.getChanges()) {
                        System.out.println("  " + change);
                    }
                } else {
                    System.out.println("OPTIMIZER: изменений нет");
                }
                System.out.println("OPTIMIZED AST:");
                System.out.println(new AstPrinter().print(optimized));

                System.out.println("--- INTERPRETER OUTPUT (original) ---");
                TreeInterpreter interpreter = new TreeInterpreter();
                interpreter.interpret(statements);
                System.out.println("--- INTERPRETER OUTPUT (optimized) ---");
                new TreeInterpreter().interpret(optimized);
                System.out.println("--- END INTERPRETER ---");
            } else {
                System.out.println("SEMANTIC ERRORS:");
                for (String err : semantic.getErrors()) {
                    System.out.println(err);
                }
            }

        } catch (Exception ex) {
            System.out.println("PARSE ERROR:");
            System.out.println(ex.getMessage());
        }
    }

    private static void testBadProgram(String source) {
        System.out.println("====================================");
        System.out.println("BAD SOURCE:");
        System.out.println(source);

        try {
            Lexer lexer = new Lexer(source);
            List<Token> tokens = new ArrayList<>();

            for (Token token : lexer.tokenize()) {
                tokens.add(token);
            }

            Parser parser = new Parser(tokens);
            List<Statement> statements = parser.parse();

            System.out.println("PARSE OK (unexpected for bad program)");

            SemanticAnalyzer semantic = new SemanticAnalyzer();
            semantic.analyze(statements);
            if (!semantic.getWarnings().isEmpty()) {
                System.out.println("SEMANTIC WARNINGS:");
                for (String w : semantic.getWarnings()) {
                    System.out.println(w);
                }
            }
            if (semantic.getErrors().isEmpty()) {
                System.out.println("ERROR: semantic analysis should have found errors, but it passed.");
            } else {
                System.out.println("EXPECTED SEMANTIC ERRORS:");
                for (String err : semantic.getErrors()) {
                    System.out.println(err);
                }
            }
        } catch (Exception ex) {
            System.out.println("EXPECTED ERROR:");
            System.out.println(ex.getMessage());
        }
    }
}