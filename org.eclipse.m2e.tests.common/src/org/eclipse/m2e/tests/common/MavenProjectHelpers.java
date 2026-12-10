/*******************************************************************************
 * Copyright (c) 2026 Aleksandar Kurtakov and others.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *      Aleksandar Kurtakov - initial API and implementation
 *******************************************************************************/

package org.eclipse.m2e.tests.common;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IProjectDescription;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.IWorkspace;
import org.eclipse.core.resources.IWorkspaceDescription;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.Status;
import org.eclipse.swt.widgets.Display;

import org.apache.maven.model.Model;

import org.eclipse.m2e.core.MavenPlugin;
import org.eclipse.m2e.core.embedder.MavenModelManager;
import org.eclipse.m2e.core.internal.IMavenConstants;
import org.eclipse.m2e.core.internal.project.ProjectConfigurationManager;
import org.eclipse.m2e.core.project.IMavenProjectFacade;
import org.eclipse.m2e.core.project.IMavenProjectImportResult;
import org.eclipse.m2e.core.project.IMavenProjectRegistry;
import org.eclipse.m2e.core.project.IProjectConfigurationManager;
import org.eclipse.m2e.core.project.IProjectCreationListener;
import org.eclipse.m2e.core.project.MavenProjectInfo;
import org.eclipse.m2e.core.project.MavenUpdateRequest;
import org.eclipse.m2e.core.project.ProjectImportConfiguration;
import org.eclipse.m2e.core.project.ResolverConfiguration;


/**
 * Static helpers for tests that work with Maven projects in the workspace.
 */
@SuppressWarnings("restriction")
public final class MavenProjectHelpers {

  /**
   * A progress monitor that processes pending UI events whenever it is notified of progress.
   */
  public static final IProgressMonitor monitor = new IProgressMonitor() {

    private final AtomicBoolean canceled = new AtomicBoolean();

    @Override
    public void beginTask(String name, int totalWork) {
      driveEvents();
    }

    @Override
    public void done() {
      driveEvents();
    }

    @Override
    public void internalWorked(double work) {
      driveEvents();
    }

    @Override
    public boolean isCanceled() {
      return canceled.get();
    }

    @Override
    public void setCanceled(boolean value) {
      canceled.set(value);
    }

    @Override
    public void setTaskName(String name) {
      driveEvents();
    }

    @Override
    public void subTask(String name) {
      driveEvents();
    }

    @Override
    public void worked(int work) {
      driveEvents();
    }
  };

  private MavenProjectHelpers() {
  }

  /**
   * Waits until the build and the other jobs m2e tests care about are done.
   */
  public static void waitForJobsToComplete() throws InterruptedException, CoreException {
    waitForJobsToComplete(monitor);
  }

  /**
   * Waits until the build and the other jobs m2e tests care about are done.
   */
  public static void waitForJobsToComplete(IProgressMonitor monitor) throws InterruptedException, CoreException {
    JobHelpers.waitForJobsToComplete(monitor);
  }

  public static void setAutoBuilding(boolean autobuilding) throws CoreException {
    IWorkspace workspace = ResourcesPlugin.getWorkspace();
    IWorkspaceDescription description = workspace.getDescription();
    description.setAutoBuilding(autobuilding);
    workspace.setDescription(description);
  }

  public static boolean isAutoBuilding() {
    return ResourcesPlugin.getWorkspace().getDescription().isAutoBuilding();
  }

  /**
   * Synchronously refreshes maven project state.
   *
   * @see IMavenProjectRegistry#refresh(MavenUpdateRequest)
   */
  public static void refreshMavenProject(IProject project) {
    MavenPlugin.getMavenProjectRegistry().refresh(new MavenUpdateRequest(project, false, false));
  }

  public static IProject createProject(String projectName, String pomResource) throws CoreException {
    try (InputStream is = new FileInputStream(pomResource)) {
      return createProject(projectName, is);
    } catch(IOException ex1) {
      throw new CoreException(Status.error(ex1.toString(), ex1));
    }
  }

  public static IProject createProject(String projectName, InputStream pomContent) throws CoreException {
    IWorkspace workspace = ResourcesPlugin.getWorkspace();
    final IProject project = workspace.getRoot().getProject(projectName);

    workspace.run(m -> {
      project.create(m);

      if(!project.isOpen()) {
        project.open(m);
      }

      IFile pomFile = project.getFile("pom.xml");
      if(!pomFile.exists()) {
        try {
          pomFile.create(pomContent, true, m);
        } catch(CoreException ex) {
          throw new CoreException(Status.error(ex.toString(), ex));
        }
      }
    }, null);

    return project;
  }

  public static IProject createExisting(String projectName, String projectLocation) throws IOException, CoreException {
    return createExisting(projectName, projectLocation, false);
  }

  public static IProject createExisting(String projectName, String projectLocation, boolean addNature)
      throws IOException, CoreException {
    IWorkspace workspace = ResourcesPlugin.getWorkspace();
    File dir = new File(workspace.getRoot().getLocation().toFile(), projectName);
    if(dir.isFile()) {
      dir = dir.getParentFile();
    }
    FileHelpers.copyDir(new File(projectLocation), dir);

    final IProject project = workspace.getRoot().getProject(projectName);

    workspace.run(m -> {
      if(!project.exists()) {
        IProjectDescription projectDescription = workspace.newProjectDescription(project.getName());
        if(addNature) {
          projectDescription.setNatureIds(new String[] {IMavenConstants.NATURE_ID});
        }
        projectDescription.setLocation(null);
        project.create(projectDescription, m);
        project.open(IResource.NONE, m);
      } else {
        project.refreshLocal(IResource.DEPTH_INFINITE, m);
      }
      ensureDefaultCharset(project, m);
    }, null);

    // emulate behavior when autobuild was not honored by ProjectRegistryRefreshJob
    if(!isAutoBuilding()) {
      refreshMavenProject(project);
    }

    return project;
  }

  /**
   * Import a test project into the Eclipse workspace
   *
   * @param pomLocation - a relative location of the pom file for the project to import
   * @return created project
   */
  public static IProject importProject(String pomLocation) throws IOException, CoreException {
    return importProject(pomLocation, new ResolverConfiguration());
  }

  /**
   * Import a test project into the Eclipse workspace
   *
   * @param pomLocation - a relative location of the pom file for the project to import
   * @param configuration - a resolver configuration to be used to configure imported project
   * @return created project
   */
  public static IProject importProject(String pomLocation, ResolverConfiguration configuration)
      throws IOException, CoreException {
    return importProject(pomLocation, configuration, null);
  }

  /**
   * Import a test project into the Eclipse workspace
   *
   * @param pomLocation - a relative location of the pom file for the project to import
   * @param configuration - a resolver configuration to be used to configure imported project
   * @param listener - listener which will get notified of the raw project creation
   * @return created project
   */
  public static IProject importProject(String pomLocation, ResolverConfiguration configuration,
      IProjectCreationListener listener) throws IOException, CoreException {
    File pomFile = new File(pomLocation);
    return importProjects(pomFile.getParentFile().getCanonicalPath(), new String[] {pomFile.getName()}, configuration,
        false, listener)[0];
  }

  /**
   * Import test projects into the Eclipse workspace
   *
   * @param basedir - a base directory for all projects to import
   * @param pomNames - a relative locations of the pom files for the projects to import
   * @param configuration - a resolver configuration to be used to configure imported projects
   * @return created projects
   */
  public static IProject[] importProjects(String basedir, String[] pomNames, ResolverConfiguration configuration)
      throws IOException, CoreException {
    return importProjects(basedir, pomNames, configuration, false);
  }

  /**
   * Import test projects into the Eclipse workspace
   *
   * @param basedir - a base directory for all projects to import
   * @param pomNames - a relative locations of the pom files for the projects to import
   * @param configuration - a resolver configuration to be used to configure imported projects
   * @return created projects
   */
  public static IProject[] importProjects(String basedir, String[] pomNames, ResolverConfiguration configuration,
      boolean skipSanityCheck) throws IOException, CoreException {
    return importProjects(basedir, pomNames, configuration, skipSanityCheck, null);
  }

  public static IProject[] importProjects(String basedir, String[] pomNames, ResolverConfiguration configuration,
      boolean skipSanityCheck, IProjectCreationListener listener) throws IOException, CoreException {
    IWorkspace workspace = ResourcesPlugin.getWorkspace();
    MavenModelManager mavenModelManager = MavenPlugin.getMavenModelManager();
    File src = new File(basedir);
    File dst = new File(workspace.getRoot().getLocation().toFile(), src.getName());
    FileHelpers.copyDir(src, dst);

    final List<MavenProjectInfo> projectInfos = new ArrayList<>();
    for(String pomName : pomNames) {
      File pomFile = new File(dst, pomName);
      Model model = mavenModelManager.readMavenModel(pomFile);
      MavenProjectInfo projectInfo = new MavenProjectInfo(pomName, pomFile, model, null);
      setBasedirRename(projectInfo);
      projectInfos.add(projectInfo);
    }

    ProjectImportConfiguration importConfiguration = new ProjectImportConfiguration(configuration);
    List<IMavenProjectImportResult> importResults = new ArrayList<>();
    IProjectConfigurationManager configManager = MavenPlugin.getProjectConfigurationManager();
    workspace.run(m -> {
      importResults.addAll(configManager.importProjects(projectInfos, importConfiguration, listener, m));
    }, configManager.getRule(), IWorkspace.AVOID_UPDATE, monitor);

    IProject[] projects = new IProject[projectInfos.size()];
    for(int i = 0; i < projectInfos.size(); i++ ) {
      IMavenProjectImportResult importResult = importResults.get(i);
      assertSame(projectInfos.get(i), importResult.getMavenProjectInfo());
      projects[i] = importResult.getProject();
      ensureDefaultCharset(projects[i], monitor);
      assertNotNull(projects[i], "Failed to import project " + projectInfos);

      /*
       * Sanity check: make sure they were all imported
       */
      if(!skipSanityCheck) {
        Model model = projectInfos.get(i).getModel();
        IMavenProjectRegistry mavenProjectRegistry = MavenPlugin.getMavenProjectRegistry();
        IMavenProjectFacade facade = mavenProjectRegistry.create(projects[i], monitor);
        if(facade == null) {
          fail("Project " + model.getGroupId() + "-" + model.getArtifactId() + "-" + model.getVersion()
              + " was not imported. Errors: "
              + WorkspaceHelpers.toString(WorkspaceHelpers.findErrorMarkers(projects[i])));
        }
      }
    }

    return projects;
  }

  public static IProject importProject(String projectName, String projectLocation,
      ResolverConfiguration configuration) throws IOException, CoreException {
    ProjectImportConfiguration importConfiguration = new ProjectImportConfiguration(configuration);
    importConfiguration.setProjectNameTemplate(projectName);
    return importProject(projectName, projectLocation, importConfiguration);
  }

  public static IProject importProject(String projectName, String projectLocation,
      final ProjectImportConfiguration importConfiguration) throws IOException, CoreException {
    IWorkspace workspace = ResourcesPlugin.getWorkspace();
    File dir = new File(workspace.getRoot().getLocation().toFile(), projectName);
    FileHelpers.copyDir(new File(projectLocation), dir);

    File pomFile = new File(dir, IMavenConstants.POM_FILE_NAME);
    Model model = MavenPlugin.getMavenModelManager().readMavenModel(pomFile);
    final MavenProjectInfo projectInfo = new MavenProjectInfo(projectName, pomFile, model, null);
    setBasedirRename(projectInfo);

    workspace.run(m -> {
      MavenPlugin.getProjectConfigurationManager().importProjects(Collections.singleton(projectInfo),
          importConfiguration, m);
      IProject project = workspace.getRoot()
          .getProject(ProjectConfigurationManager.getProjectName(importConfiguration, projectInfo.getModel()));
      assertNotNull(project, "Failed to import project " + projectInfo);
    }, MavenPlugin.getProjectConfigurationManager().getRule(), IWorkspace.AVOID_UPDATE, monitor);

    return workspace.getRoot().getProject(projectName);
  }

  private static void setBasedirRename(MavenProjectInfo projectInfo) throws IOException {
    File workspaceRoot = ResourcesPlugin.getWorkspace().getRoot().getLocation().toFile();
    File basedir = projectInfo.getPomFile().getParentFile().getCanonicalFile();

    projectInfo.setBasedirRename(
        basedir.getParentFile().equals(workspaceRoot) ? MavenProjectInfo.RENAME_REQUIRED : MavenProjectInfo.RENAME_NO);
  }

  private static void ensureDefaultCharset(IProject project, IProgressMonitor monitor) throws CoreException {
    if(project.getDefaultCharset(false) == null) {
      project.setDefaultCharset("UTF-8", monitor);
    }
  }

  /**
   * Processes all pending events if called from the UI thread.
   */
  public static void driveEvents() {
    Display current = Display.getCurrent();
    if(current != null) {
      while(current.readAndDispatch()) {
        //process all events...
      }
    }
  }
}
