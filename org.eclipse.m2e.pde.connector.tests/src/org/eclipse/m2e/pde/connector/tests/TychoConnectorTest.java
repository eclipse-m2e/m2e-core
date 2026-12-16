/*******************************************************************************
 * Copyright (c) 2022, 2026 Hannes Wellmann and others
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * https://www.eclipse.org/legal/epl-2.0.
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *   Hannes Wellmann - initial API and implementation
 *******************************************************************************/

package org.eclipse.m2e.pde.connector.tests;

import static org.eclipse.m2e.tests.common.MavenProjectHelpers.importProjects;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.monitor;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.waitForJobsToComplete;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.codehaus.plexus.util.FileUtils;
import org.eclipse.core.resources.ICommand;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IMarker;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResourceChangeListener;
import org.eclipse.core.resources.IncrementalProjectBuilder;
import org.eclipse.core.resources.ProjectScope;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IPath;
import org.eclipse.core.runtime.preferences.IEclipsePreferences;
import org.eclipse.jdt.core.IClasspathEntry;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.m2e.core.internal.IMavenConstants;
import org.eclipse.m2e.core.project.ResolverConfiguration;
import org.eclipse.m2e.tests.common.MavenProjectTest;
import org.eclipse.m2e.tests.common.WorkspaceHelpers;
import org.eclipse.pde.core.plugin.IPluginModelBase;
import org.eclipse.pde.core.plugin.PluginRegistry;
import org.eclipse.pde.core.project.IBundleProjectDescription;
import org.eclipse.pde.internal.core.natures.FeatureProject;
import org.eclipse.pde.internal.core.natures.PluginProject;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

@SuppressWarnings("restriction")
@MavenProjectTest
public class TychoConnectorTest {

	static final Set<String> PLUGIN_NATURES = Set.of(IBundleProjectDescription.PLUGIN_NATURE, JavaCore.NATURE_ID,
			IMavenConstants.NATURE_ID);
	static final Set<String> PLUGIN_BUILDERS = Set.of(PluginProject.MANIFEST_BUILDER_ID,
			PluginProject.SCHEMA_BUILDER_ID, JavaCore.BUILDER_ID, IMavenConstants.BUILDER_ID);
	static final Set<String> PLUGIN_WITH_DS_BUILDERS = Set.of(PluginProject.MANIFEST_BUILDER_ID,
			PluginProject.SCHEMA_BUILDER_ID, "org.eclipse.pde.ds.core.builder", JavaCore.BUILDER_ID,
			IMavenConstants.BUILDER_ID);
	static final Set<String> FEATURE_NATURES = Set.of(FeatureProject.NATURE, IMavenConstants.NATURE_ID);
	static final Set<String> FEATURE_BUILDERS = Set.of(FeatureProject.BUILDER_ID, IMavenConstants.BUILDER_ID);

	private IProject importTychoProject(String name) throws IOException, CoreException {
		return importProjects("projects/tycho", new String[] { name }, new ResolverConfiguration(), false, null)[0];
	}

	@Test
	public void importTychoPlugin() throws IOException, CoreException {
		IProject project = importTychoProject("pde.tycho.plugin/pom.xml");
		assertErrorFreeProjectWithBuildersAndNatures(project, PLUGIN_NATURES, PLUGIN_BUILDERS);
		assertPluginProjectExists(project, "pde.tycho.plugin");
		assertClasspathContainer(project);
	}

	@Test
	public void mavenCacheFlushOnManifestChange() throws Exception {
		IProject project = importTychoProject("pde.plugin/pom.xml");
		assertErrorFreeProjectWithBuildersAndNatures(project, PLUGIN_NATURES, PLUGIN_BUILDERS);
		assertPluginProjectExists(project, "pde.plugin");
		// assertNoMavenClasspathContainer(project);

		// Build the project with the old version
		project.build(IncrementalProjectBuilder.FULL_BUILD, monitor);

		// Change the project's version in the MANIFEST.MF and pom.xml
		modifyContent(project.getFile("META-INF/MANIFEST.MF"), content -> {
			return content.replace("Bundle-Version: 0.0.2.qualifier", "Bundle-Version: 0.0.3.qualifier");
		});
		modifyContent(project.getFile("pom.xml"), content -> {
			return content.replace("<version>0.0.2-SNAPSHOT</version>", "<version>0.0.3-SNAPSHOT</version>");
		});
		waitForJobsToComplete(); // Await refresh job completion
		project.build(IncrementalProjectBuilder.FULL_BUILD, monitor);
		// Ensure there are no validation errors due to stale caches in the
		// tycho-packaging-plugin:validate-version/id mojo
		assertNoErrorsAndWarnings(project, w -> false);
	}

	@Test
	@Disabled("This test currently only fails on the Jenkins CI")
	public void importPomlessTychoPlugin() throws IOException, CoreException {
		// TODO why .polyglot.META-INF ? Actually this should work without and m2e
		// generates the file automatically!
		IProject project = importTychoProject("pde.tycho.pomless.plugin/.polyglot.META-INF");
		assertErrorFreeProjectWithBuildersAndNatures(project, PLUGIN_NATURES, PLUGIN_BUILDERS);
		assertPluginProjectExists(project, "pde.tycho.pomless.plugin");
		assertClasspathContainer(project);
	}

	@Test
	public void importTychoPluginWithDS() throws Exception {
		IProject project = importTychoProject("pde.tycho.plugin.with.ds/pom.xml");

		// Build project to run the DS annotation processor, which also updates the
		// project build commends
		CountDownLatch projectFileUpdated = new CountDownLatch(1);
		IPath projectFile = IPath.fromOSString("pde.tycho.plugin.with.ds/.project");
		IResourceChangeListener listener = event -> {
			if (event.getDelta().findMember(projectFile) != null) {
				projectFileUpdated.countDown();
			}
		};
		project.getWorkspace().addResourceChangeListener(listener);
		project.build(IncrementalProjectBuilder.FULL_BUILD, monitor);
		for (int i = 0; !projectFileUpdated.await(200, TimeUnit.MILLISECONDS) && i < 5; i++) {
			// For an unknown reason the
			// org.eclipse.pde.ds.internal.annotations.AnnotationProcessor does not always
			// participate on the first build.
			System.out.println("importTychoPluginWithDS rebuild: " + i);
			project.build(IncrementalProjectBuilder.FULL_BUILD, monitor);
		}
		project.getWorkspace().removeResourceChangeListener(listener);

		assertErrorFreeProjectWithBuildersAndNatures(project, PLUGIN_NATURES, PLUGIN_WITH_DS_BUILDERS);
		assertPluginProjectExists(project, "pde.tycho.plugin.with.ds");
		IEclipsePreferences dsNode = new ProjectScope(project).getNode("org.eclipse.pde.ds.annotations");
		assertNotNull(dsNode);
		assertTrue(dsNode.getBoolean(org.eclipse.pde.ds.internal.annotations.Activator.PREF_ENABLED, false));
		assertEquals("V1_2", dsNode.get(org.eclipse.pde.ds.internal.annotations.Activator.PREF_SPEC_VERSION, ""));
		assertEquals("OSGI-INF", dsNode.get(org.eclipse.pde.ds.internal.annotations.Activator.PREF_PATH, ""));
	}

	@Test
	public void importTychoFeature() throws IOException, CoreException {
		IProject project = importTychoProject("pde.tycho.feature/pom.xml");
		assertErrorFreeProjectWithBuildersAndNatures(project, FEATURE_NATURES, FEATURE_BUILDERS);
	}

	@Test
	public void importPomlessTychoFeature() throws IOException, CoreException {
		IProject project = importTychoProject("pde.tycho.pomless.feature/.polyglot.feature.xml");
		assertNaturesAndBuilders(project, FEATURE_NATURES, FEATURE_BUILDERS);
		assertNoErrorsAndWarnings(project, w -> {
			try {
				return w.getResource().getName().equals(".polyglot.feature.xml")
						&& "Version is duplicate of parent version".equals(w.getAttribute(IMarker.MESSAGE));
			} catch (CoreException e) {
				throw new AssertionError(e);
			}
		});
	}

	static void copyHierarchyRootFiles(String rootPath) throws IOException {
		// Copy the files that are referenced from the later imported projects into the
		// test-workspace root
		Path wsRoot = ResourcesPlugin.getWorkspace().getRoot().getLocation().toFile().toPath();
		Files.copy(Path.of(rootPath + "/pom.xml"), wsRoot.resolve("pom.xml"));
		FileUtils.copyDirectory(new File(rootPath + "/.mvn"), wsRoot.resolve(".mvn").toFile());
	}

	static void assertErrorFreeProjectWithBuildersAndNatures(IProject project, Set<String> expectedNatures,
			Set<String> expectedBuilders) throws CoreException {
		assertNaturesAndBuilders(project, expectedNatures, expectedBuilders);
		assertNoErrorsAndWarnings(project, w -> false);
	}

	private static void assertNaturesAndBuilders(IProject project, Set<String> expectedNatures,
			Set<String> expectedBuilders) throws CoreException {
		assertEquals(expectedNatures, Set.of(project.getDescription().getNatureIds()));
		var actualBuilders = Arrays.stream(project.getDescription().getBuildSpec()).map(ICommand::getBuilderName);
		assertEquals(expectedBuilders, actualBuilders.collect(Collectors.toSet()));
	}

	private static void assertNoErrorsAndWarnings(IProject project, Predicate<IMarker> ignoredWarnings)
			throws CoreException {
		WorkspaceHelpers.assertNoErrors(project);
		List<IMarker> markers = WorkspaceHelpers.findWarningMarkers(project);
		markers.removeIf(ignoredWarnings);
		Assertions.assertEquals(0, markers.size(), "Unexpected warning markers " + WorkspaceHelpers.toString(markers));
	}

	static void assertPluginProjectExists(IProject project, String expectedBSN) {
		IPluginModelBase model = PluginRegistry.findModel(project);
		assertNotNull(model, "No Plug-in exists with id: " + expectedBSN);
		assertEquals(expectedBSN, model.getPluginBase().getId());
	}

	private static void modifyContent(IFile file, Function<String, String> modifier) throws CoreException {
		String content = file.readString();
		String newContent = modifier.apply(content);
		Assertions.assertNotEquals(content, newContent, "Content not modified: " + file);
		file.setContents(newContent.getBytes(StandardCharsets.UTF_8), true, false, monitor);
	}

	void assertClasspathContainer(IProject project) throws CoreException {
		IJavaProject javaProject = JavaCore.create(project);
		IClasspathEntry[] entries = javaProject.getRawClasspath();
		for (IClasspathEntry entry : entries) {
			if ("org.eclipse.m2e.MAVEN2_CLASSPATH_CONTAINER".equals(entry.getPath().toString())) {
				return;
			}
		}
		fail("M2EClasspath Container not found! ("
				+ Arrays.stream(entries).map(String::valueOf).collect(Collectors.joining(", ")));
	}
}
