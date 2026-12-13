/*******************************************************************************
 * Copyright (c) 2026 Contributors to the Eclipse Foundation.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/

package org.eclipse.m2e.core.internal.project.registry;

import static org.eclipse.m2e.tests.common.MavenProjectHelpers.monitor;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.jobs.IJobManager;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.m2e.core.internal.MavenPluginActivator;
import org.eclipse.m2e.tests.common.MavenProjectTest;
import org.junit.jupiter.api.Test;


/**
 * Tests that {@link ProjectRegistryManager#refresh(java.util.Collection, org.eclipse.core.runtime.IProgressMonitor)}
 * releases the workspace rule also when it cannot get it.
 */
@MavenProjectTest
public class RefreshRuleTest {

  @Test
  public void testRefreshInsideProjectRuleKeepsNoRule() throws Exception {
    IProject project = ResourcesPlugin.getWorkspace().getRoot().getProject("refreshRuleTest");
    project.create(monitor);
    project.open(monitor);
    ProjectRegistryManager manager = MavenPluginActivator.getDefault().getMavenProjectManagerImpl();

    IJobManager jobManager = Job.getJobManager();
    try {
      jobManager.beginRule(project, monitor);
      // the workspace root is not inside the project rule, so refresh cannot get it
      assertThrows(IllegalArgumentException.class,
          () -> manager.refresh(List.of(project.getFile("pom.xml")), monitor),
          "refresh must not get the workspace root inside a project rule");
    } finally {
      try {
        // fails with "does not match most recent begin: R/" when refresh kept the root rule
        jobManager.endRule(project);
      } catch(IllegalArgumentException e) {
        // release the rules this thread still holds, so that the next tests can run
        jobManager.endRule(ResourcesPlugin.getWorkspace().getRoot());
        jobManager.endRule(project);
        throw e;
      }
    }
  }
}
