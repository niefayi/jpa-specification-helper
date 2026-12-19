package io.github.morphling.jpa.processor;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Compiles test sources in memory or, for processor discovery, in a separate javac process.
 *
 * @author anyifei
 */
final class CompileTestUtil {

    private static final String PROCESSOR_CLASS =
            "io.github.morphling.jpa.processor.EntityConditionProcessor";

    private CompileTestUtil() {
    }

    /** A named source unit; the body must not include a package declaration. */
    static final class Source {
        final String className;
        final String body;

        Source(String className, String body) {
            this.className = className;
            this.body = body;
        }
    }

    static final class Result {
        final boolean success;
        final List<String> diagnostics;
        final Map<String, String> generatedSources;
        final Path classes;

        Result(boolean success, List<String> diagnostics, Map<String, String> generatedSources, Path classes) {
            this.success = success;
            this.diagnostics = diagnostics;
            this.generatedSources = generatedSources;
            this.classes = classes;
        }

        String allDiagnostics() {
            StringBuilder sb = new StringBuilder();
            for (String d : diagnostics) {
                sb.append(d).append('\n');
            }
            return sb.toString();
        }
    }

    static Result compile(List<Source> sources, String... compilerFlags) {
        Path outDir = tempDir("jpa-test-classes");
        Path srcOutDir = tempDir("jpa-test-src");
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        List<JavaFileObject> units = new ArrayList<>();
        for (Source src : sources) {
            units.add(new InMemorySource(src.className, withPackage(src.className, src.body)));
        }

        List<String> options = new ArrayList<>(Arrays.asList(
                "-classpath", System.getProperty("java.class.path"),
                "-processor", PROCESSOR_CLASS,
                "-d", outDir.toString(),
                "-s", srcOutDir.toString()
        ));
        Collections.addAll(options, compilerFlags);

        try (StandardJavaFileManager fileManager = compiler.getStandardFileManager(diagnostics, null, null)) {
            JavaCompiler.CompilationTask task =
                    compiler.getTask(null, fileManager, diagnostics, options, null, units);
            boolean ok = task.call();
            return new Result(ok, collect(diagnostics), generatedSources(srcOutDir), outDir);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Result compileWithProcessorPath(List<Source> sources, Path moduleOutput,
                                           List<Path> classPath, List<Path> processorPath)
            throws IOException, InterruptedException {
        Path outDir = Files.createDirectories(moduleOutput.resolve("classes"));
        Path srcOutDir = Files.createDirectories(moduleOutput.resolve("generated"));
        Path sourceDir = moduleOutput.resolve("sources");
        Path diagnostics = moduleOutput.resolve("javac.log");

        List<String> command = new ArrayList<>(Arrays.asList(
                javacExecutable().toString(),
                "-J-Dfile.encoding=UTF-8", "-encoding", "UTF-8",
                "-classpath", classPath(classPath),
                "-processorpath", classPath(processorPath),
                "-d", outDir.toString(),
                "-s", srcOutDir.toString()
        ));
        for (Source src : sources) {
            Path sourceFile = sourceDir.resolve(src.className.replace('.', '/') + ".java");
            Files.createDirectories(sourceFile.getParent());
            Files.write(sourceFile, withPackage(src.className, src.body).getBytes(StandardCharsets.UTF_8));
            command.add(sourceFile.toString());
        }

        // In-process javac processor discovery can see the test JVM's class loader.
        ProcessBuilder builder = new ProcessBuilder(command)
                .redirectErrorStream(true)
                .redirectOutput(diagnostics.toFile());
        builder.environment().keySet().removeAll(Arrays.asList(
                "CLASSPATH", "JDK_JAVAC_OPTIONS", "JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS"));
        Process javac = builder.start();
        int exitCode;
        try {
            exitCode = javac.waitFor();
        } catch (InterruptedException e) {
            javac.destroyForcibly();
            throw e;
        }
        return new Result(exitCode == 0, Files.readAllLines(diagnostics, StandardCharsets.UTF_8),
                generatedSources(srcOutDir), outDir);
    }

    private static Path javacExecutable() {
        Path javaHome = Paths.get(System.getProperty("java.home"));
        String executable = File.separatorChar == '\\' ? "javac.exe" : "javac";
        Path javac = javaHome.resolve("bin").resolve(executable);
        // On JDK 8 java.home may point to the JDK's jre directory.
        if (!Files.isRegularFile(javac) && javaHome.getFileName().toString().equals("jre")) {
            return javaHome.resolveSibling("bin").resolve(executable);
        }
        return javac;
    }

    private static String classPath(List<Path> entries) {
        return entries.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator));
    }

    private static String withPackage(String className, String body) {
        int idx = className.lastIndexOf('.');
        if (idx < 0) {
            return body;
        }
        return "package " + className.substring(0, idx) + ";\n\n" + body;
    }

    private static Path tempDir(String prefix) {
        try {
            return Files.createTempDirectory(prefix);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static List<String> collect(DiagnosticCollector<JavaFileObject> diagnostics) {
        List<String> result = new ArrayList<>();
        for (Diagnostic<? extends JavaFileObject> d : diagnostics.getDiagnostics()) {
            String source = d.getSource() != null ? " @ " + d.getSource().getName() : "";
            result.add(d.getKind() + ": " + d.getMessage(null) + source);
        }
        return result;
    }

    private static Map<String, String> generatedSources(Path srcOutDir) {
        Map<String, String> result = new LinkedHashMap<>();
        if (!Files.isDirectory(srcOutDir)) {
            return result;
        }
        try (Stream<Path> walk = Files.walk(srcOutDir)) {
            walk.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".java"))
                    .forEach(p -> {
                        String rel = srcOutDir.relativize(p).toString().replace(File.separatorChar, '.');
                        String name = rel.substring(0, rel.length() - ".java".length());
                        try {
                            result.put(name, new String(Files.readAllBytes(p), StandardCharsets.UTF_8));
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    });
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        return result;
    }

    private static final class InMemorySource extends SimpleJavaFileObject {
        private final String content;

        InMemorySource(String className, String content) {
            super(URI.create("string:///" + className.replace('.', '/') + Kind.SOURCE.extension),
                    Kind.SOURCE);
            this.content = content;
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return content;
        }
    }
}
