package io.github.b077as.jpack.docs;

import io.github.b077as.jpack.build.AppConfig;
import io.github.b077as.jpack.maven.PackageMojo;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The settings page of the docs names every setting, and says truthfully where each one can be written. */
class SettingsDocsTest {

    /** A row of a table: {@code | `name` | pom, json, -D | ...}. */
    private static final Pattern ROW = Pattern.compile("(?m)^\\| `(\\w+)` \\| ([^|]+?) \\|");
    private static final Pattern PROPERTY = Pattern.compile("property = \"jpack\\.(\\w+)\"");

    @Test
    void everySettingIsDocumented() throws IOException {
        Set<String> pom = fields(PackageMojo.class);
        pom.removeAll(List.of("project", "session"));       // Maven fills these in
        Set<String> json = fields(AppConfig.class);
        Set<String> property = new TreeSet<>();
        Matcher bound = PROPERTY.matcher(Files.readString(Path.of("../jpack-maven-plugin/src/main/java/io/github/b077as/jpack/maven/PackageMojo.java")));
        while (bound.find()) {
            property.add(bound.group(1));
        }

        Map<String, String> expected = new TreeMap<>();
        Set<String> all = new TreeSet<>(pom);
        all.addAll(json);
        for (String name : all) {
            List<String> where = new ArrayList<>();
            if (pom.contains(name)) {
                where.add("pom");
            }
            if (json.contains(name)) {
                where.add("json");
            }
            if (property.contains(name)) {
                where.add("-D");
            }
            expected.put(name, String.join(", ", where));
        }

        Map<String, String> documented = new TreeMap<>();
        Matcher row = ROW.matcher(Files.readString(Path.of("pages/reference/settings.md")));
        while (row.find()) {
            documented.put(row.group(1), row.group(2));
        }
        assertEquals(expected, documented, "jpack-docs/pages/reference/settings.md");
    }

    private static Set<String> fields(Class<?> type) {
        Set<String> names = new TreeSet<>();
        for (Field field : type.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) && !field.isSynthetic()) {
                names.add(field.getName());
            }
        }
        return names;
    }
}
