/*
 * Copyright (c) Forge Development LLC
 * SPDX-License-Identifier: LGPL-2.1-only
 */
package net.minecraftforge.gitversion.gradle;

import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.artifacts.ProjectDependency;
import org.gradle.api.file.Directory;
import org.gradle.api.project.IsolatedProject;
import org.gradle.api.tasks.TaskProvider;

// NOTE: See GitVersion
public sealed interface GitVersionExtension extends GitVersion permits GitVersionExtensionInternal {
    String NAME = "gitversion";


    GitVersion of(ProjectDependency project);

    default GitVersion of(Project project) {
        return this.of(project.getIsolated());
    }

    default GitVersion of(IsolatedProject project) {
        return this.of(project.getProjectDirectory());
    }

    GitVersion of(Directory directory);


    /* TASKS */

    /// Registers a `versionReport` task that prints the computed version for the root project and
    /// every subproject, so a maintainer can see per-project freshness at a glance.
    ///
    /// Concise by default (project and version only). Run `./gradlew versionReport` for the short
    /// table, or with `-PversionReportVerbose` for the full table (tag, offset, published) plus the
    /// explanation and summary lines. Use `-PversionReportHelp` for usage and a worked example.
    ///
    /// Isolated-projects and configuration-cache safe: each project's version data is exchanged as a
    /// file through the outgoing-configuration bridge (`provideFile`/`consumeFile`), so the
    /// root task never touches another project's task graph at execution time.
    ///
    /// **Not isolated-project compatible for registration.** This is a debugging aid for verifying
    /// GitVersion setup; it requires a full `Project` at configuration time to enumerate subprojects
    /// and register the per-project data tasks. The *execution* is isolated-project safe.
    TaskProvider<? extends Task> versionReport();
}
