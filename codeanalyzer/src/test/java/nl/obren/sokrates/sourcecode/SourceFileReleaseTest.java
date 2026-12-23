package nl.obren.sokrates.sourcecode;

import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SourceFileReleaseTest {
    @Test
    void releasedLinesAreComputedAgainAndTheLongLinesCountIsKept() {
        SourceFile file = new SourceFile(new File("A.java"),
                "class A {\n  // comment\n  String s = \"" + StringUtils.repeat("x", 130) + "\";\n\n  int i;\n}");
        List<String> cleaned = file.getCleanedLines();
        List<String> cleanedForDuplication = file.getCleanedLinesForDuplication();
        assertEquals(1, file.getLongLinesCount(SourceFile.LONG_LINE_LENGTH));

        file.releaseCleanedLines();
        file.releaseCleanedLinesForDuplication();

        assertEquals(1, file.getLongLinesCount(SourceFile.LONG_LINE_LENGTH));
        assertEquals(3, file.getLongLinesCount(5));
        assertNotSame(cleaned, file.getCleanedLines());
        assertEquals(cleaned, file.getCleanedLines());
        assertEquals(cleanedForDuplication, file.getCleanedLinesForDuplication());
    }
}
