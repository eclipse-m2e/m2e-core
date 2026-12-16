/*******************************************************************************
 * Copyright (c) 2026 Aman Poonia and others
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *      Aman Poonia - initial API and implementation
 *******************************************************************************/

package org.eclipse.m2e.jdt.tests;

import static org.eclipse.m2e.tests.common.MavenProjectHelpers.importProjects;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.setAutoBuilding;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.setAutomaticallyUpdateConfiguration;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.waitForJobsToComplete;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IWorkspace;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.FileLocator;
import org.eclipse.jdt.core.IClasspathEntry;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.m2e.core.MavenPlugin;
import org.eclipse.m2e.core.embedder.MavenModelManager;
import org.eclipse.m2e.core.project.MavenProjectInfo;
import org.eclipse.m2e.core.project.ProjectImportConfiguration;
import org.eclipse.m2e.core.project.ResolverConfiguration;
import org.eclipse.m2e.tests.common.MavenProjectTest;
import org.eclipse.m2e.tests.common.WorkspaceHelpers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;


/**
 * Visibility of the test classes of a workspace project that produces a test-jar must follow Maven, per consumer:
 * a test-jar dependency in compile scope is visible to main and test code of the consumer, in test scope to the test
 * code of the consumer only, and a plain dependency never exposes test classes. The producer itself must keep its
 * {@code test} flag, so that it is not affected by (and does not leak to) other projects.
 * <p>
 * Test projects: module-a produces the test-jar; module-b depends on it as {@code type=test-jar} (compile), module-c as
 * {@code classifier=tests} (compile), module-d has a plain dependency (main code does not use test classes), module-e a
 * test-scoped test-jar, module-f both a plain and a test-scoped one, module-g a plain dependency whose main code wrongly
 * uses a test class (must fail), module-h is a producer that consumes module-a's test-jar in test scope, module-i
 * consumes module-h's test-jar in compile scope.
 */
@MavenProjectTest
public class TestJarWorkspaceResolutionTest {

  @BeforeEach
  public void setUp() throws Exception {
    setAutomaticallyUpdateConfiguration(true);
    setAutoBuilding(true);
  }

  @Test
  public void testJarTypeInCompileScopeIsVisibleToMainCode() throws Exception {
    importModules("module-a", "module-b");
    assertProducerKeepsTestFlag("module-a");
    assertNoErrors("module-a", "module-b");
  }

  @Test
  public void testJarClassifierInCompileScopeIsVisibleToMainCode() throws Exception {
    importModules("module-a", "module-c");
    assertProducerKeepsTestFlag("module-a");
    assertNoErrors("module-a", "module-c");
  }

  @Test
  public void plainDependencyDoesNotExposeTestClasses() throws Exception {
    importModules("module-a", "module-d");
    assertProducerKeepsTestFlag("module-a");
    assertNoErrors("module-a", "module-d");
  }

  /** Maven rejects main code using test classes of a plain dependency, the IDE must not be more permissive. */
  @Test
  public void plainDependencyMainCodeCannotUseTestClasses() throws Exception {
    importModules("module-a", "module-g");
    assertProducerKeepsTestFlag("module-a");
    assertFalse(WorkspaceHelpers.findErrorMarkers(project("module-g")).isEmpty(),
        "main code of module-g must not see test classes of module-a");
  }

  @Test
  public void testScopedTestJarIsVisibleToTestCode() throws Exception {
    importModules("module-a", "module-e");
    assertProducerKeepsTestFlag("module-a");
    assertNoErrors("module-a", "module-e");
  }

  @Test
  public void plainAndTestScopedTestJarOnSameProducer() throws Exception {
    importModules("module-a", "module-f");
    assertProducerKeepsTestFlag("module-a");
    assertNoErrors("module-a", "module-f");
  }

  @Test
  public void producerImportedAfterConsumer() throws Exception {
    importModules("module-b");
    importAdditionalModule("module-a");
    assertProducerKeepsTestFlag("module-a");
    assertNoErrors("module-a", "module-b");
  }

  @Test
  public void mixedConsumersOfOneProducer() throws Exception {
    importModules("module-a", "module-b", "module-d", "module-e");
    assertProducerKeepsTestFlag("module-a");
    assertNoErrors("module-a", "module-b", "module-d", "module-e");
  }

  /** A producer that consumes another test-jar must still compile its own tests, as test code. */
  @Test
  public void producerThatConsumesTestJarAndIsConsumedInCompileScope() throws Exception {
    importModules("module-a", "module-h", "module-i");
    assertProducerKeepsTestFlag("module-a");
    assertProducerKeepsTestFlag("module-h");
    assertNoErrors("module-a", "module-h", "module-i");
  }

  private static void importModules(String... modules) throws IOException, CoreException, InterruptedException {
    File baseDir = new File(FileLocator
        .toFileURL(TestJarWorkspaceResolutionTest.class.getResource("/projects/testJarWorkspace/module-a/pom.xml"))
        .getFile()).getParentFile().getParentFile();
    waitForJobsToComplete();
    String[] poms = Arrays.stream(modules).map(m -> m + "/pom.xml").toArray(String[]::new);
    importProjects(baseDir.getAbsolutePath(), poms, new ResolverConfiguration());
    waitForJobsToComplete();
  }

  /** Imports a module from the copy made by {@link #importModules}, without copying again (which would wipe the others). */
  private static void importAdditionalModule(String module) throws IOException, CoreException, InterruptedException {
    File pomFile = new File(ResourcesPlugin.getWorkspace().getRoot().getLocation().toFile(),
        "testJarWorkspace/" + module + "/pom.xml");
    MavenModelManager modelManager = MavenPlugin.getMavenModelManager();
    MavenProjectInfo info = new MavenProjectInfo(module, pomFile, modelManager.readMavenModel(pomFile), null);
    ResolverConfiguration configuration = new ResolverConfiguration();
    ResourcesPlugin.getWorkspace().run(m -> MavenPlugin.getProjectConfigurationManager().importProjects(List.of(info),
        new ProjectImportConfiguration(configuration), null, m), MavenPlugin.getProjectConfigurationManager().getRule(),
        IWorkspace.AVOID_UPDATE, null);
    waitForJobsToComplete();
  }

  private static IProject project(String name) {
    return ResourcesPlugin.getWorkspace().getRoot().getProject(name);
  }

  private static void assertProducerKeepsTestFlag(String name) throws CoreException {
    List<IClasspathEntry> testSources = Arrays.stream(JavaCore.create(project(name)).getRawClasspath())
        .filter(e -> e.getEntryKind() == IClasspathEntry.CPE_SOURCE)
        .filter(e -> e.getPath().toString().endsWith("src/test/java")).toList();
    assertFalse(testSources.isEmpty(), name + " must have a src/test/java source folder");
    for(IClasspathEntry entry : testSources) {
      assertTrue(entry.isTest(), name + ": test flag must be kept on " + entry.getPath());
    }
  }

  private static void assertNoErrors(String... names) throws CoreException {
    for(String name : names) {
      assertTrue(WorkspaceHelpers.findErrorMarkers(project(name)).isEmpty(),
          name + " has errors: " + WorkspaceHelpers.toString(WorkspaceHelpers.findErrorMarkers(project(name))));
    }
  }
}
