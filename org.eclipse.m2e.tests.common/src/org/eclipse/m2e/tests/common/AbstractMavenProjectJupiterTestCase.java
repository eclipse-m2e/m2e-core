/*******************************************************************************
 * Copyright (c) 2008-2026 Sonatype, Inc.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *      Sonatype, Inc. - initial API and implementation
 *******************************************************************************/

package org.eclipse.m2e.tests.common;

import java.io.File;
import java.io.FileFilter;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestInfo;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IMarker;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IWorkspace;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IPath;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.Status;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.jdt.core.IClasspathEntry;
import org.eclipse.jdt.core.JavaModelException;

import org.eclipse.m2e.core.MavenPlugin;
import org.eclipse.m2e.core.embedder.IMavenConfiguration;
import org.eclipse.m2e.core.internal.MavenPluginActivator;
import org.eclipse.m2e.core.internal.project.registry.ProjectRegistryRefreshJob;
import org.eclipse.m2e.core.lifecyclemapping.model.PluginExecutionAction;
import org.eclipse.m2e.core.project.IArchetype;
import org.eclipse.m2e.core.project.IMavenProjectFacade;
import org.eclipse.m2e.core.project.IMavenProjectRegistry;
import org.eclipse.m2e.core.project.IProjectCreationListener;
import org.eclipse.m2e.core.project.MavenProjectChangedEvent;
import org.eclipse.m2e.core.project.ProjectImportConfiguration;
import org.eclipse.m2e.core.project.ResolverConfiguration;
import org.eclipse.m2e.jdt.MavenJdtPlugin;
import org.eclipse.m2e.jdt.internal.BuildPathManager;


/**
 * Base class for JUnit Jupiter tests that work with Maven projects in the workspace. New tests should be annotated
 * with {@link MavenProjectTest} instead, and use the static helpers of {@link MavenProjectHelpers}.
 * <p>
 * Subclasses that override {@link #setUp()} or {@link #tearDown()} must annotate the override with
 * {@link BeforeEach} or {@link AfterEach} again: Jupiter does not run overridden lifecycle methods otherwise.
 */
@SuppressWarnings("restriction")
@MavenProjectTest
public abstract class AbstractMavenProjectJupiterTestCase {

  protected static final boolean STOP_ON_FAILED_TEST = MavenProjectTestExtension.STOP_ON_FAILED_TEST;

  public static final int DELETE_RETRY_COUNT = MavenProjectHelpers.DELETE_RETRY_COUNT;

  public static final long DELETE_RETRY_DELAY = MavenProjectHelpers.DELETE_RETRY_DELAY;

  protected static final IProgressMonitor monitor = MavenProjectHelpers.monitor;

  protected IWorkspace workspace;

  protected File repo;

  protected ProjectRegistryRefreshJob projectRefreshJob;

  protected Job downloadSourcesJob;

  protected IMavenConfiguration mavenConfiguration;

  /**
   * The name of the currently running test method.
   */
  protected String testName;

  @BeforeEach
  void initTestName(TestInfo testInfo) {
    testName = testInfo.getTestMethod().map(Method::getName).orElse(testInfo.getDisplayName());
  }

  /**
   * Initializes the fields of this class. {@link MavenProjectTestExtension} prepares the workspace before this runs.
   */
  @BeforeEach
  public void setUp() throws Exception {
    workspace = ResourcesPlugin.getWorkspace();
    mavenConfiguration = MavenPlugin.getMavenConfiguration();
    projectRefreshJob = MavenPluginActivator.getDefault().getProjectManagerRefreshJob();
    downloadSourcesJob = ((BuildPathManager) MavenJdtPlugin.getDefault().getBuildpathManager()).getDownloadSourcesJob();
    repo = MavenProjectHelpers.getLocalRepository();
  }

  protected void useSettings(String settings) throws IOException, CoreException {
    MavenProjectHelpers.useSettings(settings);
  }

  /**
   * Does nothing: {@link MavenProjectTestExtension} cleans up the workspace after this and all other
   * {@link AfterEach} methods of the test class ran. Kept for subclasses that call it.
   */
  @AfterEach
  public void tearDown() throws Exception {
  }

  /**
   * @since 1.6.0
   */
  protected void setAutoBuilding(boolean autobuilding) throws CoreException {
    MavenProjectHelpers.setAutoBuilding(autobuilding);
  }

  /**
   * @since 1.6.0
   */
  protected boolean isAutoBuilding() {
    return MavenProjectHelpers.isAutoBuilding();
  }

  /**
   * @since 1.6.0
   */
  protected void setAutomaticallyUpdateConfiguration(boolean update) {
    MavenProjectHelpers.setAutomaticallyUpdateConfiguration(update);
  }

  /**
   * Synchronously refreshes maven project state.
   *
   * @see IMavenProjectRegistry#refresh(Collection, IProgressMonitor)
   * @since 1.6.0
   */
  protected void refreshMavenProject(IProject project) {
    MavenProjectHelpers.refreshMavenProject(project);
  }

  protected void deleteProject(String projectName) throws CoreException, InterruptedException {
    MavenProjectHelpers.deleteProject(projectName);
  }

  protected void deleteProject(IProject project) throws InterruptedException, CoreException {
    MavenProjectHelpers.deleteProject(project);
  }
  protected IProject createProject(String projectName, final String pomResource) throws CoreException {
    try (InputStream is = new FileInputStream(pomResource)) {
      return createProject(projectName, is);
    } catch(IOException ex1) {
      throw new CoreException(Status.error(ex1.toString(), ex1));
    }
  }

  protected IProject createProject(String projectName, InputStream pomContent) throws CoreException {
    return MavenProjectHelpers.createProject(projectName, pomContent);
  }

  protected IProject createExisting(String projectName, String projectLocation) throws IOException, CoreException {
    return createExisting(projectName, projectLocation, false);
  }

  protected IProject createExisting(String projectName, String projectLocation, boolean addNature)
      throws IOException, CoreException {
    return MavenProjectHelpers.createExisting(projectName, projectLocation, addNature);
  }

  /**
   * Import a test project into the Eclipse workspace
   *
   * @param pomLocation - a relative location of the pom file for the project to import
   * @return created project
   */
  protected IProject importProject(String pomLocation) throws IOException, CoreException {
    return importProject(pomLocation, new ResolverConfiguration());
  }

  /**
   * Import a test project into the Eclipse workspace
   *
   * @param pomLocation - a relative location of the pom file for the project to import
   * @param configuration - a resolver configuration to be used to configure imported project
   * @return created project
   */
  protected IProject importProject(String pomLocation, ResolverConfiguration configuration)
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
  protected IProject importProject(String pomLocation, ResolverConfiguration configuration,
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
  protected IProject[] importProjects(String basedir, String[] pomNames, ResolverConfiguration configuration)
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
  protected IProject[] importProjects(String basedir, String[] pomNames, ResolverConfiguration configuration,
      boolean skipSanityCheck) throws IOException, CoreException {
    return importProjects(basedir, pomNames, configuration, skipSanityCheck, null);
  }

  protected IProject[] importProjects(String basedir, String[] pomNames, ResolverConfiguration configuration,
      boolean skipSanityCheck, IProjectCreationListener listener) throws IOException, CoreException {
    return MavenProjectHelpers.importProjects(basedir, pomNames, configuration, skipSanityCheck, listener);
  }

  protected IProject importProject(String projectName, String projectLocation, ResolverConfiguration configuration)
      throws IOException, CoreException {
    ProjectImportConfiguration importConfiguration = new ProjectImportConfiguration(configuration);
    importConfiguration.setProjectNameTemplate(projectName);
    return importProject(projectName, projectLocation, importConfiguration);
  }

  protected IProject importProject(String projectName, String projectLocation,
      final ProjectImportConfiguration importConfiguration) throws IOException, CoreException {
    return MavenProjectHelpers.importProject(projectName, projectLocation, importConfiguration);
  }

  protected void waitForJobsToComplete() throws InterruptedException, CoreException {
    MavenProjectHelpers.waitForJobsToComplete();
  }

  public static void waitForJobsToComplete(IProgressMonitor monitor) throws InterruptedException, CoreException {
    MavenProjectHelpers.waitForJobsToComplete(monitor);
  }

  protected IClasspathEntry[] getMavenContainerEntries(IProject project) throws JavaModelException {
    return MavenProjectHelpers.getMavenContainerEntries(project);
  }

  protected static String toString(IMarker[] markers) {
    return WorkspaceHelpers.toString(markers);
  }

  protected static String toString(List<IMarker> markers) {
    return WorkspaceHelpers.toString(markers);
  }

  protected void copyContent(IProject project, String from, String to) throws Exception {
    MavenProjectHelpers.copyContent(project, from, to);
  }

  protected void copyContent(IProject project, String from, String to, boolean waitForJobsToComplete) throws Exception {
    MavenProjectHelpers.copyContent(project, from, to, waitForJobsToComplete);
  }

  protected void copyContent(IProject project, File from, String to) throws Exception {
    MavenProjectHelpers.copyContent(project, from, to);
  }

  protected static <T> T withDefaultLifecycleMapping(PluginExecutionAction defaultAction, Callable<T> action)
      throws Exception {
    return MavenProjectHelpers.withDefaultLifecycleMapping(defaultAction, action);
  }

  public static void copyDir(File src, File dst) throws IOException {
    FileHelpers.copyDir(src, dst);
  }

  public static void copyDir(File src, File dst, FileFilter filter) throws IOException {
    FileHelpers.copyDir(src, dst, filter);
  }

  protected static List<IMarker> findErrorMarkers(IProject project) throws CoreException {
    return WorkspaceHelpers.findErrorMarkers(project);
  }

  protected static List<IMarker> findMarkers(IProject project, int targetSeverity) throws CoreException {
    return WorkspaceHelpers.findMarkers(project, targetSeverity);
  }

  protected static void assertNoErrors(IProject project) throws CoreException {
    WorkspaceHelpers.assertNoErrors(project);
  }

  protected static void assertMavenNature(IProject project) throws CoreException {
    MavenProjectHelpers.assertMavenNature(project);
  }

  /**
   * Returns a set of projects that were affected by specified collection of events
   *
   * @since 1.6.0
   */
  protected static Set<IProject> getProjectsFromEvents(Collection<MavenProjectChangedEvent> events) {
    return MavenProjectHelpers.getProjectsFromEvents(events);
  }

  protected void injectRedirectingWagons() throws Exception {
    MavenProjectHelpers.injectRedirectingWagons();
  }

  protected Collection<IProject> createProjectsFromArchetype(final String projectName, final IArchetype archetype,
      final IPath location) throws CoreException {
    return MavenProjectHelpers.createProjectsFromArchetype(projectName, archetype, location);
  }

  protected Collection<IProject> createProjectsFromArchetype(final String projectName, final IArchetype archetype,
      Map<String, String> properties, final IPath location) throws CoreException {
    return MavenProjectHelpers.createProjectsFromArchetype(projectName, archetype, properties, location);
  }

  /**
   * Nullifies all transient IMavenProjectFacade fields, which should have roughly the same effect as writing it to
   * workspace state and reading it back after workspace restart.
   */
  protected void deserializeFromWorkspaceState(final IMavenProjectFacade projectFacade) throws IllegalAccessException {
    MavenProjectHelpers.deserializeFromWorkspaceState(projectFacade);
  }

  public static Set<IFile> getPomFiles(IProject... projects) {
    return MavenProjectHelpers.getPomFiles(projects);
  }

  public static void driveEvents() {
    MavenProjectHelpers.driveEvents();
  }
}
