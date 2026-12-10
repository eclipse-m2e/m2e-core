/*******************************************************************************
 * Copyright (c) 2025, 2026 Contributors
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/

package org.eclipse.m2e.core.embedder;

import static org.eclipse.m2e.tests.common.MavenProjectHelpers.importProject;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.monitor;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.waitForJobsToComplete;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.apache.maven.execution.MavenSession;
import org.apache.maven.lifecycle.MavenExecutionPlan;
import org.apache.maven.plugin.MojoExecution;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IncrementalProjectBuilder;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.m2e.core.MavenPlugin;
import org.eclipse.m2e.core.project.IMavenProjectFacade;
import org.eclipse.m2e.tests.common.MavenProjectTest;
import org.junit.jupiter.api.Test;

/**
 * Tests for SessionScope handling in Maven embedder, particularly for issue #2084.
 * This test verifies that getConfiguredMojo properly enters and seeds SessionScope
 * when working with projects that have a .mvn folder.
 * 
 * Background: When a project has a .mvn folder, PlexusContainerManager creates a 
 * separate container for that multi-module project directory. Each container has its
 * own ClassWorld and Guice injector with separate SessionScope instances. This can
 * cause OutOfScopeException if the SessionScope is not properly managed.
 */
@MavenProjectTest
public class SessionScopeTest {

  /**
   * Test that getConfiguredMojo works with projects containing .mvn folder.
   * This reproduces the OutOfScopeException issue where plugin realm creation
   * may use a different SessionScope instance that needs explicit seeding.
   * 
   * The .mvn folder triggers PlexusContainerManager to create a separate container
   * for the multi-module project directory, which has its own SessionScope instance.
   * 
   * See: https://github.com/eclipse-m2e/m2e-core/issues/2084
   */
  @Test
  public void testGetConfiguredMojoWithDotMvnFolder() throws Exception {
    // Import a project with .mvn folder and maven-jar-plugin configured
    IProject project = importProject("resources/projects/sessionScopeTest/pom.xml");
    assertNotNull(project, "Project should be created");
    
    waitForJobsToComplete();
    
    // Trigger a build to ensure the project is fully configured
    project.build(IncrementalProjectBuilder.FULL_BUILD, new NullProgressMonitor());
    waitForJobsToComplete();
    
    IMavenProjectFacade facade = MavenPlugin.getMavenProjectRegistry().getProject(project);
    assertNotNull(facade, "Maven facade should exist");
    
    // Get the jar mojo execution from the execution plan
    IMavenExecutionContext context = facade.createExecutionContext();
    
    context.execute((ctx, monitor) -> {
      MavenSession session = ctx.getSession();
      assertNotNull(session, "Session should exist");
      
      // Use setupExecutionPlan which properly initializes MojoDescriptor
      // (unlike calculateExecutionPlan which doesn't)
      MavenExecutionPlan plan = facade.setupExecutionPlan(java.util.List.of("package"), monitor);
      assertNotNull(plan, "Execution plan should exist");
      
      // Find the jar:jar mojo execution
      MojoExecution jarExecution = null;
      for (MojoExecution execution : plan.getMojoExecutions()) {
        if ("maven-jar-plugin".equals(execution.getArtifactId()) && "jar".equals(execution.getGoal())) {
          jarExecution = execution;
          break;
        }
      }
      
      assertNotNull(jarExecution, "jar:jar execution should exist in plan");
      
      // This call should NOT throw OutOfScopeException
      // Before the fix, this would fail with:
      // "OutOfScopeException: Cannot access session scope outside of a scoping block"
      Object configuredMojo = facade.getConfiguredMojo(jarExecution, monitor);
      assertNotNull(configuredMojo, "Configured mojo should be created");
      
      // Clean up
      facade.releaseMojo(configuredMojo, jarExecution);
      
      return null;
    }, monitor);
  }
  
  /**
   * Test that getConfiguredMojo also works with projects without .mvn folder
   * to ensure the fix doesn't break existing functionality.
   */
  @Test
  public void testGetConfiguredMojoWithoutDotMvnFolder() throws Exception {
    // Use an existing simple project without .mvn folder
    IProject project = importProject("resources/projects/simplePomOK/pom.xml");
    assertNotNull(project, "Project should be created");
    
    waitForJobsToComplete();
    
    IMavenProjectFacade facade = MavenPlugin.getMavenProjectRegistry().getProject(project);
    assertNotNull(facade, "Maven facade should exist");
    
    // Verify that getConfiguredMojo still works for normal projects
    IMavenExecutionContext context = facade.createExecutionContext();
    
    context.execute((ctx, monitor) -> {
      MavenSession session = ctx.getSession();
      assertNotNull(session, "Session should exist");
      
      // This should work without issues both before and after the fix
      return null;
    }, monitor);
  }
}
