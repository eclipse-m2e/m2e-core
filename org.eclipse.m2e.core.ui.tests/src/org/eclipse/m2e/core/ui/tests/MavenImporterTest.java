/*******************************************************************************
 * Copyright (c) 2016, 2026 Red Hat Inc.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/

package org.eclipse.m2e.core.ui.tests;

import static org.eclipse.m2e.tests.common.FileHelpers.copyDir;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.monitor;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.refreshMavenProject;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.waitForJobsToComplete;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.io.FileUtils;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IWorkspaceRoot;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.m2e.core.MavenPlugin;
import org.eclipse.m2e.core.project.IMavenProjectFacade;
import org.eclipse.m2e.core.ui.internal.project.MavenProjectConfigurator;
import org.eclipse.m2e.tests.common.MavenProjectTest;
import org.eclipse.ui.internal.wizards.datatransfer.SmartImportJob;
import org.eclipse.ui.wizards.datatransfer.ProjectConfigurator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;


@SuppressWarnings("restriction")
@MavenProjectTest
public class MavenImporterTest {

  private File projectDirectory;

  @BeforeEach
  public void setUp() throws IOException {
    projectDirectory = new File(Files.createTempDirectory("m2e-tests").toFile(), "example1");
    projectDirectory.mkdirs();
    copyDir(new File("resources/projects/example1"), projectDirectory);

    // Make sure projects don't have Eclipse metadata set
    new File(projectDirectory, ".project").delete();
    new File(projectDirectory, ".classpath").delete();
    new File(projectDirectory, "module1/.project").delete();
    new File(projectDirectory, "module1/.classpath").delete();
  }

  @AfterEach
  public void tearDown() throws IOException {
    FileUtils.deleteDirectory(this.projectDirectory.getParentFile());
  }

  @Test
  public void test() throws Exception {
    Set<IProject> newProjects = null;
    SmartImportJob job = new SmartImportJob(projectDirectory, Collections.emptySet(), true, true);

    Map<File, List<ProjectConfigurator>> proposals = job.getImportProposals(monitor);
    Assertions.assertEquals(2, proposals.size(), "Expected 2 projects to import"); //$NON-NLS-1$
    boolean mavenConfiguratorFound = false;
    for(ProjectConfigurator configurator : proposals.values().iterator().next()) {
      if(configurator instanceof MavenProjectConfigurator) {
        mavenConfiguratorFound = true;
      }
    }
    Assertions.assertTrue(mavenConfiguratorFound, "Maven configurator not found while checking directory"); //$NON-NLS-1$

    // accept proposals
    job.setDirectoriesToImport(proposals.keySet());

    IWorkspaceRoot wsRoot = ResourcesPlugin.getWorkspace().getRoot();
    Set<IProject> beforeImport = new HashSet<>(Arrays.asList(wsRoot.getProjects()));
    job.run(monitor);
    job.join();
    newProjects = new HashSet<>(Arrays.asList(wsRoot.getProjects()));
    newProjects.removeAll(beforeImport);
    Assertions.assertEquals(2, newProjects.size(), "Expected only 2 new projects"); //$NON-NLS-1$
    for(IProject project : newProjects) {
      Assertions.assertTrue(
          project.getLocation().toFile().getCanonicalPath().startsWith(projectDirectory.getCanonicalPath()));
      refreshMavenProject(project);
      waitForJobsToComplete();
      IMavenProjectFacade mavenProject = MavenPlugin.getMavenProjectRegistry().getProject(project);
      Assertions.assertNotNull(mavenProject, "Project not configured as Maven"); //$NON-NLS-1$
    }
  }

  @Test
  public void testRootWithoutPom() throws Exception {
    Set<IProject> newProjects = null;
    // important part here is the "getParentFile()"
    SmartImportJob job = new SmartImportJob(projectDirectory.getParentFile(), Collections.emptySet(), true, true);

    Map<File, List<ProjectConfigurator>> proposals = job.getImportProposals(monitor);
    Assertions.assertEquals(2, proposals.size(), "Expected 2 projects to import"); //$NON-NLS-1$
    boolean mavenConfiguratorFound = false;
    for(ProjectConfigurator configurator : proposals.values().iterator().next()) {
      if(configurator instanceof MavenProjectConfigurator) {
        mavenConfiguratorFound = true;
      }
    }
    Assertions.assertTrue(mavenConfiguratorFound, "Maven configurator not found while checking directory"); //$NON-NLS-1$

    // accept proposals
    job.setDirectoriesToImport(proposals.keySet());

    IWorkspaceRoot wsRoot = ResourcesPlugin.getWorkspace().getRoot();
    Set<IProject> beforeImport = new HashSet<>(Arrays.asList(wsRoot.getProjects()));
    job.run(monitor);
    job.join();
    newProjects = new HashSet<>(Arrays.asList(wsRoot.getProjects()));
    newProjects.removeAll(beforeImport);
    Assertions.assertEquals(2, newProjects.size(), "Expected only 2 new projects"); //$NON-NLS-1$
    for(IProject project : newProjects) {
      Assertions.assertTrue(
          project.getLocation().toFile().getCanonicalPath().startsWith(projectDirectory.getCanonicalPath()));
      refreshMavenProject(project);
      waitForJobsToComplete();
      IMavenProjectFacade mavenProject = MavenPlugin.getMavenProjectRegistry().getProject(project);
      Assertions.assertNotNull(mavenProject, "Project not configured as Maven"); //$NON-NLS-1$
    }
  }
}
