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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IProjectDescription;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.IWorkspace;
import org.eclipse.core.resources.IWorkspaceDescription;
import org.eclipse.core.resources.IWorkspaceRunnable;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IPath;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.core.runtime.OperationCanceledException;
import org.eclipse.core.runtime.Status;
import org.eclipse.jdt.core.IClasspathContainer;
import org.eclipse.jdt.core.IClasspathEntry;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.core.JavaModelException;
import org.eclipse.swt.widgets.Display;

import org.codehaus.plexus.PlexusContainer;
import org.codehaus.plexus.component.composition.CycleDetectedInComponentGraphException;
import org.codehaus.plexus.component.repository.ComponentDescriptor;

import org.apache.maven.artifact.repository.ArtifactRepository;
import org.apache.maven.model.Model;
import org.apache.maven.wagon.Wagon;

import org.eclipse.m2e.core.MavenPlugin;
import org.eclipse.m2e.core.embedder.IMavenConfiguration;
import org.eclipse.m2e.core.embedder.MavenModelManager;
import org.eclipse.m2e.core.internal.IMavenConstants;
import org.eclipse.m2e.core.internal.MavenPluginActivator;
import org.eclipse.m2e.core.internal.preferences.MavenConfigurationImpl;
import org.eclipse.m2e.core.internal.project.ProjectConfigurationManager;
import org.eclipse.m2e.core.internal.project.registry.MavenProjectFacade;
import org.eclipse.m2e.core.lifecyclemapping.model.PluginExecutionAction;
import org.eclipse.m2e.core.project.IArchetype;
import org.eclipse.m2e.core.project.IMavenProjectFacade;
import org.eclipse.m2e.core.project.IMavenProjectImportResult;
import org.eclipse.m2e.core.project.IMavenProjectRegistry;
import org.eclipse.m2e.core.project.IProjectConfigurationManager;
import org.eclipse.m2e.core.project.IProjectCreationListener;
import org.eclipse.m2e.core.project.MavenProjectChangedEvent;
import org.eclipse.m2e.core.project.MavenProjectInfo;
import org.eclipse.m2e.core.project.MavenUpdateRequest;
import org.eclipse.m2e.core.project.ProjectImportConfiguration;
import org.eclipse.m2e.core.project.ResolverConfiguration;
import org.eclipse.m2e.core.ui.internal.M2EUIPluginActivator;
import org.eclipse.m2e.jdt.internal.BuildPathManager;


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

  public static final int DELETE_RETRY_COUNT = 10;

  public static final long DELETE_RETRY_DELAY = 6000L;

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

  /**
   * Makes the Maven project configuration not update automatically when a pom changes, or update again.
   */
  public static void setAutomaticallyUpdateConfiguration(boolean update) {
    ((MavenConfigurationImpl) MavenPlugin.getMavenConfiguration()).setAutomaticallyUpdateConfiguration(update);
  }

  /**
   * Returns the base directory of the local Maven repository.
   */
  public static File getLocalRepository() throws CoreException {
    @SuppressWarnings("deprecation")
    ArtifactRepository localRepository = MavenPlugin.getMaven().getLocalRepository();
    return new File(localRepository.getBasedir());
  }

  /**
   * Uses the given file as Maven user settings. {@link MavenProjectTestExtension} restores the previous settings after
   * the test.
   */
  public static void useSettings(String settings) throws IOException, CoreException {
    String userSettingsFile = new File(settings).getCanonicalFile().getAbsolutePath();
    MavenPlugin.getMavenConfiguration().setUserSettingsFile(userSettingsFile);
  }

  public static void deleteProject(String projectName) throws CoreException, InterruptedException {
    deleteProject(ResourcesPlugin.getWorkspace().getRoot().getProject(projectName));
  }

  /**
   * Deletes the project, retrying {@value #DELETE_RETRY_COUNT} times while it fails.
   */
  public static void deleteProject(IProject project) throws InterruptedException, CoreException {
    Exception cause = null;
    for(int i = 0; i < DELETE_RETRY_COUNT; i++ ) {
      try {
        doDeleteProject(project);
      } catch(InterruptedException | OperationCanceledException e) {
        throw e;
      } catch(Exception e) {
        cause = e;
        Thread.sleep(DELETE_RETRY_DELAY);
        continue;
      }

      // all clear
      return;
    }

    // must be a timeout
    throw new CoreException(Status.error("Could not delete project", cause));
  }

  private static void doDeleteProject(IProject project) throws CoreException, InterruptedException {
    waitForJobsToComplete(monitor);

    ResourcesPlugin.getWorkspace().run(m -> {
      if(project.exists()) {
        deleteMember(".classpath", project, m);
        deleteMember(".project", project, m);
        project.delete(false, true, m);
      }
    }, new NullProgressMonitor());
  }

  private static void deleteMember(String name, IProject project, IProgressMonitor monitor) throws CoreException {
    IResource member = project.findMember(name);
    if(member != null && member.exists()) {
      member.delete(true, monitor);
    }
  }

  /**
   * Copies the content of the project file {@code from} to the project file {@code to}, then waits for the jobs to
   * complete.
   */
  public static void copyContent(IProject project, String from, String to) throws Exception {
    copyContent(project, project.getFile(from).getContents(), to, true);
  }

  /**
   * Copies the content of the project file {@code from} to the project file {@code to}.
   */
  public static void copyContent(IProject project, String from, String to, boolean waitForJobsToComplete)
      throws Exception {
    copyContent(project, project.getFile(from).getContents(), to, waitForJobsToComplete);
  }

  /**
   * Copies the content of the file {@code from} to the project file {@code to}, then waits for the jobs to complete.
   */
  public static void copyContent(IProject project, File from, String to) throws Exception {
    copyContent(project, new FileInputStream(from), to, true);
  }

  /**
   * closes contents stream
   */
  private static void copyContent(IProject project, InputStream contents, String to, boolean waitForJobsToComplete)
      throws CoreException, IOException, InterruptedException {
    IFile file;
    try (contents) {
      file = project.getFile(to);
      if(!file.exists()) {
        file.create(contents, IResource.FORCE, monitor);
      } else {
        file.setContents(contents, IResource.FORCE, monitor);
      }
    }
    if(waitForJobsToComplete) {
      // emulate behavior when autobuild was not honored by ProjectRegistryRefreshJob
      if(!isAutoBuilding() && file.getParent().getType() == IResource.PROJECT && "pom.xml".equals(file.getName())) {
        refreshMavenProject(project);
      }
      waitForJobsToComplete();
    }
  }

  public static IClasspathEntry[] getMavenContainerEntries(IProject project) throws JavaModelException {
    IJavaProject javaProject = JavaCore.create(project);
    IClasspathContainer container = BuildPathManager.getMaven2ClasspathContainer(javaProject);
    return container.getClasspathEntries();
  }

  /**
   * Runs the action with the given default action for plugin executions that have no lifecycle mapping.
   */
  public static <T> T withDefaultLifecycleMapping(PluginExecutionAction defaultAction, Callable<T> action)
      throws Exception {
    IMavenConfiguration configuration = MavenPlugin.getMavenConfiguration();
    PluginExecutionAction oldvalue = configuration.getDefaultMojoExecutionAction();
    try {
      configuration.setDefaultMojoExecutionAction(defaultAction);
      return action.call();
    } finally {
      configuration.setDefaultMojoExecutionAction(oldvalue);
    }
  }

  public static void assertMavenNature(IProject project) throws CoreException {
    assertTrue(project.hasNature(IMavenConstants.NATURE_ID), "project " + project.getName() + " has no maven nature");
  }

  /**
   * Returns a set of projects that were affected by specified collection of events
   */
  public static Set<IProject> getProjectsFromEvents(Collection<MavenProjectChangedEvent> events) {
    Set<IProject> projects = new HashSet<>();
    for(MavenProjectChangedEvent event : events) {
      projects.add(event.getSource().getProject());
    }
    return projects;
  }

  public static Set<IFile> getPomFiles(IProject... projects) {
    return Stream.of(projects).map(p -> p.getFile(IMavenConstants.POM_FILE_NAME)).collect(Collectors.toSet());
  }

  /**
   * Makes Maven use {@link FilexWagon} and {@link HttxWagon} for their protocols.
   */
  public static void injectRedirectingWagons() throws Exception {
    injectWagon(FilexWagon.class, FilexWagon.PROTOCOL);
    injectWagon(HttxWagon.class, HttxWagon.PROTOCOL);
  }

  private static void injectWagon(Class<? extends Wagon> wagonClass, String wagonRoleHint)
      throws CoreException, CycleDetectedInComponentGraphException {
    PlexusContainer container = MavenPlugin.getMaven().lookup(PlexusContainer.class);
    if(container.getContainerRealm().getResource(wagonClass.getName().replace('.', '/') + ".class") == null) {
      container.getContainerRealm().importFrom(wagonClass.getClassLoader(), wagonClass.getName());
      ComponentDescriptor<Wagon> descriptor = new ComponentDescriptor<>();
      descriptor.setRealm(container.getContainerRealm());
      descriptor.setRoleClass(Wagon.class);
      descriptor.setImplementationClass(wagonClass);
      descriptor.setRoleHint(wagonRoleHint);
      descriptor.setInstantiationStrategy("per-lookup");
      container.addComponentDescriptor(descriptor);
    }
  }

  public static Collection<IProject> createProjectsFromArchetype(String projectName, IArchetype archetype,
      IPath location) throws CoreException {
    return createProjectsFromArchetype(projectName, archetype, Map.of(), location);
  }

  public static Collection<IProject> createProjectsFromArchetype(String projectName, IArchetype archetype,
      Map<String, String> properties, IPath location) throws CoreException {
    List<IProject> eclipseProjects = new ArrayList<>();
    ResourcesPlugin.getWorkspace().run((IWorkspaceRunnable) m -> {
      Collection<MavenProjectInfo> projects = M2EUIPluginActivator.getDefault().getArchetypePlugin().getGenerator()
          .createArchetypeProjects(location, archetype, //
              projectName, projectName, "0.0.1-SNAPSHOT", "test", //
              properties, monitor);
      MavenPlugin.getProjectConfigurationManager()
          .importProjects(projects, new ProjectImportConfiguration(), null, monitor).stream()
          .filter(r -> r.getProject() != null && r.getProject().exists()).map(r -> r.getProject())
          .forEach(eclipseProjects::add);

    }, MavenPlugin.getProjectConfigurationManager().getRule(), IWorkspace.AVOID_UPDATE, monitor);
    try {
      waitForJobsToComplete();
    } catch(InterruptedException e) {
      fail("Interrupted");
    }
    return eclipseProjects;
  }

  /**
   * Nullifies all transient IMavenProjectFacade fields, which should have roughly the same effect as writing it to
   * workspace state and reading it back after workspace restart.
   */
  public static void deserializeFromWorkspaceState(IMavenProjectFacade projectFacade) throws IllegalAccessException {
    // pretend it was deserialized from workspace state
    for(Field field : projectFacade.getClass().getDeclaredFields()) {
      if(Modifier.isTransient(field.getModifiers())) {
        field.setAccessible(true);
        field.set(projectFacade, null);
      }
    }
    MavenPluginActivator.getDefault().getMavenProjectManagerImpl().putMavenProject((MavenProjectFacade) projectFacade,
        null);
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

  /**
   * Processes UI events until the condition is met or the timeout expires. Must be called from the UI thread.
   *
   * @return whether the condition was met
   */
  public static boolean waitForCondition(Display display, long timeoutMillis, BooleanSupplier condition) {
    long deadline = System.currentTimeMillis() + timeoutMillis;
    while(!condition.getAsBoolean()) {
      if(System.currentTimeMillis() > deadline) {
        return false;
      }
      if(!display.readAndDispatch()) {
        // wake up sleep() regularly to check the condition again
        display.timerExec(50, () -> {
        });
        display.sleep();
      }
    }
    return true;
  }
}
