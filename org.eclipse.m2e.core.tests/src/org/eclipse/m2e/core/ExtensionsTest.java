/*******************************************************************************
 * Copyright (c) 2022, 2026 Christoph Läubrich and others.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/
package org.eclipse.m2e.core;

import static org.eclipse.m2e.tests.common.FileHelpers.copyDir;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.createExisting;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.importProject;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.importProjects;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.monitor;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.waitForJobsToComplete;
import static org.eclipse.m2e.tests.common.WorkspaceHelpers.assertNoErrors;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.util.Collection;

import org.apache.maven.AbstractMavenLifecycleParticipant;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IncrementalProjectBuilder;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.Adapters;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.m2e.core.embedder.IComponentLookup;
import org.eclipse.m2e.core.project.IMavenProjectFacade;
import org.eclipse.m2e.core.project.ResolverConfiguration;
import org.eclipse.m2e.tests.common.MavenProjectTest;
import org.eclipse.m2e.tests.common.WorkspaceHelpers;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

@MavenProjectTest
public class ExtensionsTest {
	@Test
	public void testProjectExtensions() throws Exception {
		IProject project = createExisting("projectExtension", "resources/projects/projectExtension/", false);
		waitForJobsToComplete(monitor);
		IMavenProjectFacade facade = Adapters.adapt(project, IMavenProjectFacade.class);
		Assertions.assertNotNull(facade);
		IComponentLookup projectLookup = facade.getComponentLookup();
		Collection<AbstractMavenLifecycleParticipant> participantList = projectLookup
				.lookupCollection(AbstractMavenLifecycleParticipant.class);
		assertTrue(participantList.isEmpty(), "Should not return a project scoped extension");
		Collection<AbstractMavenLifecycleParticipant> buildParticipants = facade.createExecutionContext()
				.execute((context, monitor) -> {
					assertNotNull(context.getSession().getCurrentProject(), "context has no project!");
					return context.getComponentLookup().lookupCollection(AbstractMavenLifecycleParticipant.class);
				}, monitor);
		assertFalse(buildParticipants.isEmpty(), "the must be at laest one build participant!");
		Collection<AbstractMavenLifecycleParticipant> participantListAfterCall = projectLookup
				.lookupCollection(AbstractMavenLifecycleParticipant.class);
		assertTrue(participantListAfterCall.isEmpty(), "Should not return a project scoped extension");
	}

	@Test
	public void testCoreExtension() throws Exception {
		IProject project = importPomlessProject("pomless", "bundle/pom.xml");
		waitForJobsToComplete(monitor);
		assertEquals("my.bundle", project.getName());
		assertNotNull(project.getNature("org.eclipse.m2e.core.maven2Nature"));
	}

	@Test
	public void testLoadSameExtensionFromMultipleLocations() throws Exception {
		IProject project1 = importPomlessProject("pomless", "bundle/pom.xml");
		waitForJobsToComplete(monitor);
		assertEquals("my.bundle", project1.getName());

		IProject project2 = importPomlessProject("pomless2", "bundle2/pom.xml");
		waitForJobsToComplete(monitor);
		assertEquals("my.bundle2", project2.getName());
	}

	@Test
	public void testReloadExtensionAfterDeletion() throws Exception {
		IProject project = importPomlessProject("pomless", "bundle/pom.xml");

		waitForJobsToComplete(monitor);
		assertEquals("my.bundle", project.getName());

		WorkspaceHelpers.cleanWorkspace();

		project = importPomlessProject("pomless", "bundle/pom.xml");
		waitForJobsToComplete(monitor);
		assertEquals("my.bundle", project.getName());
	}

	@Test
	public void testMavenConfigWithCoreExtension() throws Exception {
		IProject project = importPomlessProject("mavenConfig", "bundle/pom.xml");

		assertEquals("my.bundle3", project.getName());
		assertTrue(project.hasNature("org.eclipse.m2e.core.maven2Nature"));
		assertNoErrors(project);
	}

	@Test
	public void testCopyResourcesWithMVNFolder() throws Exception {
		IProject project = importProject("resources/projects/resourcesWithMVNFolder/pom.xml");
		project.build(IncrementalProjectBuilder.FULL_BUILD, monitor);
		WorkspaceHelpers.assertNoErrors(project);
		IFile file = project.getFile("target/classes/file.txt");
		assertTrue(file.exists());
		assertEquals("foo-bar-content", new String(file.getContents().readAllBytes()));
	}

	@Test
	public void testGitVersioningExtension() throws Exception {
		// Pre-initialize git repo in workspace (required by the extension to activate)
		File projectDir = new File(ResourcesPlugin.getWorkspace().getRoot().getLocation().toFile(),
				"gitVersioningExtension");
		copyDir(new File("resources/projects/gitVersioningExtension"), projectDir);
		assertEquals(0, new ProcessBuilder("git", "init").directory(projectDir).start().waitFor());
		assertEquals(0, new ProcessBuilder("git", "add", ".").directory(projectDir).start().waitFor());
		assertEquals(0,
				new ProcessBuilder("git", "-c", "user.email=test@test.com", "-c", "user.name=Test", "commit", "-m",
						"init").directory(projectDir).start().waitFor());
		// Import project - the extension modifies the model, stripping InputLocation metadata
		IProject project = importProject("resources/projects/gitVersioningExtension/pom.xml");
		waitForJobsToComplete(new NullProgressMonitor());
		// Without the fix, Model.getLocation("") returns null causing NPE in
		// AnnotationMappingMetadataSource and SourceLocationHelper
		assertNoErrors(project);
	}

	@Test
	public void testPomlessWorkspaceBuild() throws Exception {
		IProject project = importPomlessProject("pomless", "bundle/pom.xml");
		waitForJobsToComplete(monitor);
		assertEquals("my.bundle", project.getName());
		assertNotNull(project.getNature("org.eclipse.m2e.core.maven2Nature"));
		project.build(IncrementalProjectBuilder.FULL_BUILD, monitor);
		IFile file = project.getFile("some.txt");
		assertTrue(file.exists(), "Expected file not created");
		assertEquals("Hello from my.bundle:1.0.0-SNAPSHOT", file.readString());
	}

	private IProject importPomlessProject(String rootProject, String... poms) throws IOException, CoreException {
		IProject[] projects = importProjects("resources/projects/" + rootProject + "/", poms,
				new ResolverConfiguration(), false);
		assertEquals(1, projects.length);
		return projects[0];
	}
}
