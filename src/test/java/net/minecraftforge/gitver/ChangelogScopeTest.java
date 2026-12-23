/*
 * Copyright (c) Forge Development LLC
 * SPDX-License-Identifier: LGPL-2.1-only
 */
package net.minecraftforge.gitver;

import net.minecraftforge.gitver.api.GitVersion;
import org.eclipse.jgit.api.Git;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/// Tests that a project's changelog is scoped to the same path scope as its version number:
/// a sub-project's changelog only contains commits that touch its own folder (plus any shared
/// includes), while a root that counts its sub-projects keeps the full repository log.
class ChangelogScopeTest {
    private static final String ROOT_ONLY   = "root only change";
    private static final String SUB_A_ONLY  = "sub-a only change";
    private static final String SUB_B_ONLY  = "sub-b only change";
    private static final String ROOT_AND_A  = "both root and sub-a change";

    @TempDir
    Path tempDir;

    private File repo;
    private Git git;

    private void write(String relativePath, String content) throws Exception {
        var path = repo.toPath().resolve(relativePath);
        if (path.getParent() != null) Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }

    @BeforeEach
    void setup() throws Exception {
        repo = tempDir.toFile();
        git = Git.init().setDirectory(repo).call();

        Files.writeString(repo.toPath().resolve(".gitversion.toml"), """
                [root]
                tag = "test-"
                count_subprojects = true

                [sub-a]

                [sub-b]
                """);

        // Commit 0: baseline, tagged as the changelog anchor.
        Files.writeString(repo.toPath().resolve("root.txt"), "initial");
        git.add().addFilepattern(".").call();
        git.commit().setMessage("initial commit").setSign(false).call();
        org.eclipse.jgit.revwalk.RevObject head;
        try (var rw = new org.eclipse.jgit.revwalk.RevWalk(git.getRepository())) {
            head = rw.parseCommit(git.getRepository().resolve("HEAD"));
        }
        git.tag().setName("test-1.0").setObjectId(head).call();

        // Commit A: touches only the root.
        Files.writeString(repo.toPath().resolve("root.txt"), "a");
        git.add().addFilepattern(".").call();
        git.commit().setMessage(ROOT_ONLY).setSign(false).call();

        // Commit B: touches only sub-a.
        write("sub-a/test.txt", "b");
        git.add().addFilepattern(".").call();
        git.commit().setMessage(SUB_A_ONLY).setSign(false).call();

        // Commit C: touches only sub-b.
        write("sub-b/test.txt", "c");
        git.add().addFilepattern(".").call();
        git.commit().setMessage(SUB_B_ONLY).setSign(false).call();

        // Commit D: touches the root AND sub-a.
        write("root.txt", "d");
        write("sub-a/test.txt", "d");
        git.add().addFilepattern(".").call();
        git.commit().setMessage(ROOT_AND_A).setSign(false).call();
    }

    @AfterEach
    void teardown() throws Exception {
        if (git != null) git.close();
    }

    private GitVersion version(File project) throws Exception {
        return GitVersion.builder()
            .root(repo)
            .project(project)
            .config(new File(repo, ".gitversion.toml"))
            .strict(true)
            .build();
    }

    private String changelog(File project) throws Exception {
        try (var gv = version(project)) {
            return gv.generateChangelog("test-1.0", null, true);
        }
    }

    @Test
    void root_keepsFullRepoLog() throws Exception {
        var log = changelog(repo);
        assertTrue(log.contains(ROOT_ONLY),   "root should include a root-only commit");
        assertTrue(log.contains(SUB_A_ONLY),  "root (counting sub-projects) should include sub-a's commit");
        assertTrue(log.contains(SUB_B_ONLY),  "root (counting sub-projects) should include sub-b's commit");
        assertTrue(log.contains(ROOT_AND_A),  "root should include the mixed commit");
    }

    @Test
    void subProject_isScopedToOwnFolder() throws Exception {
        var subA = changelog(repo.toPath().resolve("sub-a").toFile());
        assertTrue(subA.contains(SUB_A_ONLY), "sub-a should include its own commit");
        assertTrue(subA.contains(ROOT_AND_A), "sub-a should include a commit that touched its folder");
        assertFalse(subA.contains(SUB_B_ONLY), "sub-a must NOT include sub-b's commit");
        assertFalse(subA.contains(ROOT_ONLY),  "sub-a must NOT include a root-only commit");

        var subB = changelog(repo.toPath().resolve("sub-b").toFile());
        assertTrue(subB.contains(SUB_B_ONLY), "sub-b should include its own commit");
        assertFalse(subB.contains(SUB_A_ONLY),  "sub-b must NOT include sub-a's commit");
        assertFalse(subB.contains(ROOT_ONLY),   "sub-b must NOT include a root-only commit");
        assertFalse(subB.contains(ROOT_AND_A),  "sub-b must NOT include a commit that only touched root + sub-a");
    }

    @Test
    void subProjects_areNotByteIdentical() throws Exception {
        var subA = changelog(repo.toPath().resolve("sub-a").toFile());
        var subB = changelog(repo.toPath().resolve("sub-b").toFile());
        var root = changelog(repo);

        assertNotEquals(subA, subB, "the two sub-projects should produce different changelogs");
        assertNotEquals(root, subA, "root's full log should differ from sub-a's scoped log");
        assertNotEquals(root, subB, "root's full log should differ from sub-b's scoped log");
    }
}
