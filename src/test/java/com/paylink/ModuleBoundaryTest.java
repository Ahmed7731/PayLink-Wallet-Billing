package com.paylink;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Checks the rule of ADR 0002: a module may only use the api package of another module.
 * It reads the source files, so it needs no database. The package com.paylink.common is shared by all modules.
 */
class ModuleBoundaryTest {

    private static final Path SOURCE_ROOT = Path.of("src", "main", "java", "com", "paylink");
    private static final Pattern IMPORT = Pattern.compile("^import\\s+(?:static\\s+)?com\\.paylink\\.(\\w+)\\.(\\w+)\\.",
            Pattern.MULTILINE);

    @Test
    void modulesOnlyImportThePublicApiOfOtherModules() throws IOException {
        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.walk(SOURCE_ROOT)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String module = SOURCE_ROOT.relativize(file).getName(0).toString();
                if (module.endsWith(".java")) {
                    continue;
                }
                Matcher matcher = IMPORT.matcher(Files.readString(file));
                while (matcher.find()) {
                    String otherModule = matcher.group(1);
                    String layer = matcher.group(2);
                    boolean allowed = otherModule.equals(module) || otherModule.equals("common")
                            || layer.equals("api");
                    if (!allowed) {
                        violations.add(file + " imports " + otherModule + "." + layer);
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(), "Modules may only import other modules through their api package:\n"
                + String.join("\n", violations));
    }
}
