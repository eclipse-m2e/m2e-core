/*******************************************************************************
 * Copyright (c) 2026 Vector Informatik GmbH and others
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/

package org.eclipse.m2e.core.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.eclipse.core.runtime.ILogListener;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.core.runtime.Platform;
import org.eclipse.m2e.core.MavenPlugin;
import org.eclipse.m2e.core.embedder.ArtifactKey;
import org.eclipse.m2e.core.embedder.IMavenConfiguration;
import org.eclipse.m2e.tests.common.MavenProjectTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@MavenProjectTest
public class MavenArtifactIdentifierTest {

  private static final ArtifactKey ARTIFACT = new ArtifactKey("org.example", "some.bundle", "1.0.0", null);

  private static final String SOURCES_PATH = "org/example/some.bundle/1.0.0/some.bundle-1.0.0-sources.jar";

  @TempDir
  Path tempDir;

  private final IMavenConfiguration configuration = MavenPlugin.getMavenConfiguration();

  private final List<IStatus> logged = new CopyOnWriteArrayList<>();

  private final ILogListener logListener = (status, plugin) -> {
    if(status.getMessage().contains(ARTIFACT.toString())) {
      logged.add(status);
    }
  };

  private String originalUserSettings;

  @BeforeEach
  void setUp() {
    originalUserSettings = configuration.getUserSettingsFile();
    Platform.addLogListener(logListener);
  }

  @AfterEach
  void tearDown() throws Exception {
    Platform.removeLogListener(logListener);
    configuration.setUserSettingsFile(originalUserSettings);
  }

  @Test
  void missingSourcesAreLookedUpOnceAndNotReportedAsError() throws Exception {
    useRepositories(fileRepository("artifacts"), fileRepository("plugins"));

    assertNull(resolveSources());
    assertNull(resolveSources());

    assertEquals(List.of(IStatus.INFO), loggedSeverities());
  }

  @Test
  void failedLookupIsReportedAsError() throws Exception {
    String unreachable = "http://localhost:1/";
    useRepositories(unreachable, unreachable);

    assertNull(resolveSources());

    assertEquals(List.of(IStatus.ERROR), loggedSeverities());
  }

  @Test
  void availableSourcesAreResolved() throws Exception {
    String artifactRepository = fileRepository("artifacts");
    Path sources = tempDir.resolve("artifacts").resolve(SOURCES_PATH);
    Files.createDirectories(sources.getParent());
    Files.createFile(sources);
    useRepositories(artifactRepository, fileRepository("plugins"));

    assertNotNull(resolveSources());

    assertEquals(List.of(), loggedSeverities());
  }

  private static Path resolveSources() {
    return MavenArtifactIdentifier.resolveSourceLocation(ARTIFACT, new NullProgressMonitor());
  }

  private List<Integer> loggedSeverities() {
    return logged.stream().map(IStatus::getSeverity).toList();
  }

  private String fileRepository(String name) throws Exception {
    return Files.createDirectories(tempDir.resolve(name)).toUri().toString();
  }

  // Both repositories override "central", so that the test never accesses the network
  private void useRepositories(String artifactRepository, String pluginRepository) throws Exception {
    Path settings = tempDir.resolve("settings.xml");
    Files.writeString(settings, """
        <settings>
          <localRepository>%s</localRepository>
          <profiles>
            <profile>
              <id>test</id>
              <repositories>
                <repository><id>central</id><url>%s</url></repository>
              </repositories>
              <pluginRepositories>
                <pluginRepository><id>central</id><url>%s</url></pluginRepository>
              </pluginRepositories>
            </profile>
          </profiles>
          <activeProfiles>
            <activeProfile>test</activeProfile>
          </activeProfiles>
        </settings>
        """.formatted(tempDir.resolve("local"), artifactRepository, pluginRepository));
    configuration.setUserSettingsFile(settings.toString());
  }

}
