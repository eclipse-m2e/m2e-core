/*******************************************************************************
 * Copyright (c) 2026 Contributors to the Eclipse Foundation and others
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/

package org.eclipse.m2e.core.internal.project;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.After;
import org.junit.Test;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.Status;

import org.apache.maven.artifact.Artifact;
import org.apache.maven.artifact.resolver.filter.CumulativeScopeArtifactFilter;
import org.apache.maven.lifecycle.LifecycleExecutionException;
import org.apache.maven.lifecycle.internal.LifecycleDependencyResolver;
import org.apache.maven.project.MavenProject;

import org.eclipse.m2e.core.MavenPlugin;
import org.eclipse.m2e.core.project.IMavenProjectFacade;
import org.eclipse.m2e.core.project.IMavenProjectRegistry;
import org.eclipse.m2e.tests.common.AbstractMavenProjectTestCase;


/**
 * A dependency that failed to resolve resolves once the project that provides it is imported, without restarting
 * Eclipse.
 * <p>
 * Maven's {@code ProjectArtifactsCache} keeps failed resolutions and throws them again for a later request with the
 * same key. Mojos that need dependency resolution go through it, as {@code bnd-maven-plugin:bnd-process} does on
 * every build of a bundle project, so a stored failure from before the import kept failing that mojo for the rest of
 * the session.
 */
public class ProjectArtifactsCacheTest extends AbstractMavenProjectTestCase {

  private static final String PROJECTS = "resources/projects/projectArtifactsCache/";

  @After
  public void clearWorkspace() throws Exception {
    for(IProject project : ResourcesPlugin.getWorkspace().getRoot().getProjects()) {
      project.delete(true, null);
    }
  }

  @Test
  public void aFailedResolutionIsNotReplayedOnceTheMissingProjectIsImported() throws Exception {
    IProject consumer = importProject(PROJECTS + "consumer/pom.xml");
    waitForJobsToComplete(monitor);

    Throwable beforeImport = null;
    try {
      resolveDependencies(consumer);
      fail("library is in no repository and not in the workspace, so it cannot resolve yet");
    } catch(CoreException expected) {
      beforeImport = expected.getCause();
      assertTrue(String.valueOf(beforeImport), beforeImport instanceof LifecycleExecutionException);
    }

    importProject(PROJECTS + "library/pom.xml");
    waitForJobsToComplete(monitor);

    Set<Artifact> artifacts;
    try {
      artifacts = resolveDependencies(consumer);
    } catch(CoreException afterImport) {
      assertNotSame("the failure from before the import was thrown again from Maven's ProjectArtifactsCache",
          beforeImport, afterImport.getCause());
      throw afterImport;
    }
    Set<String> resolved = new HashSet<>();
    for(Artifact artifact : artifacts) {
      resolved.add(artifact.getArtifactId());
    }
    assertEquals(Set.of("library"), resolved);
  }

  /**
   * Resolves the project's compile dependencies the way the lifecycle does before running a mojo that requires them,
   * in the execution context a workspace build uses, which resolves from workspace projects first.
   */
  private Set<Artifact> resolveDependencies(IProject project) throws CoreException {
    IMavenProjectRegistry registry = MavenPlugin.getMavenProjectRegistry();
    IMavenProjectFacade facade = registry.getProject(project);
    return registry.execute(facade, (context, m) -> {
      MavenProject mavenProject = context.getSession().getCurrentProject();
      LifecycleDependencyResolver resolver = context.getComponentLookup().lookup(LifecycleDependencyResolver.class);
      try {
        resolver.resolveProjectDependencies(mavenProject, List.of(Artifact.SCOPE_COMPILE),
            List.of(Artifact.SCOPE_COMPILE), context.getSession(), false, new HashSet<>());
      } catch(LifecycleExecutionException ex) {
        throw new CoreException(Status.error(ex.getMessage(), ex));
      }
      // as MojoExecutor does after resolving: without a filter, getArtifacts() is always empty
      mavenProject.setArtifactFilter(new CumulativeScopeArtifactFilter(List.of(Artifact.SCOPE_COMPILE)));
      return mavenProject.getArtifacts();
    }, monitor);
  }
}
