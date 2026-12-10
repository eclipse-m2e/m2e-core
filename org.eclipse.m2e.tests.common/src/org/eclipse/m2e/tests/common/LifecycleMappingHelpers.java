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

import static org.eclipse.m2e.tests.common.MavenProjectHelpers.importProjects;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.monitor;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.waitForJobsToComplete;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.runtime.CoreException;

import org.codehaus.plexus.util.xml.pull.XmlPullParserException;

import org.apache.maven.plugin.MojoExecution;
import org.apache.maven.project.MavenProject;

import org.eclipse.m2e.core.MavenPlugin;
import org.eclipse.m2e.core.internal.MavenPluginActivator;
import org.eclipse.m2e.core.internal.lifecyclemapping.DefaultPluginExecutionMetadata;
import org.eclipse.m2e.core.internal.lifecyclemapping.LifecycleMappingFactory;
import org.eclipse.m2e.core.internal.lifecyclemapping.LifecycleMappingResult;
import org.eclipse.m2e.core.internal.lifecyclemapping.model.LifecycleMappingMetadataSource;
import org.eclipse.m2e.core.internal.project.registry.MavenProjectFacade;
import org.eclipse.m2e.core.lifecyclemapping.model.IPluginExecutionMetadata;
import org.eclipse.m2e.core.project.IMavenProjectFacade;
import org.eclipse.m2e.core.project.ResolverConfiguration;
import org.eclipse.m2e.core.project.configurator.MojoExecutionKey;


/**
 * Static helpers for tests of lifecycle mapping.
 */
@SuppressWarnings("restriction")
public final class LifecycleMappingHelpers {

  private LifecycleMappingHelpers() {
  }

  /**
   * Imports the project, waits for the jobs to complete and returns its facade.
   */
  public static IMavenProjectFacade importMavenProject(String basedir, String pomName) throws Exception {
    IProject[] project = importProjects(basedir, new String[] {pomName}, new ResolverConfiguration());
    waitForJobsToComplete();

    return MavenPlugin.getMavenProjectRegistry().create(project[0], monitor);
  }

  public static LifecycleMappingMetadataSource loadLifecycleMappingMetadataSource(String metadataFilename)
      throws IOException, XmlPullParserException {
    File metadataFile = new File(metadataFilename);
    assertTrue(metadataFile.exists(), "File does not exist:" + metadataFile.getAbsolutePath());
    try (InputStream in = new FileInputStream(metadataFile)) {
      return LifecycleMappingFactory.createLifecycleMappingMetadataSource(in);
    }
  }

  /**
   * Creates new partially initialised MavenProjectFacade instance
   */
  public static MavenProjectFacade newMavenProjectFacade(IFile pom) throws CoreException {
    MavenProject mavenProject = MavenPlugin.getMaven().readProject(pom.getLocation().toFile(), monitor);
    return new MavenProjectFacade(MavenPluginActivator.getDefault().getMavenProjectManagerImpl(), pom, mavenProject,
        new ResolverConfiguration());
  }

  public static List<MojoExecutionKey> getNotCoveredMojoExecutions(IMavenProjectFacade facade) {
    List<MojoExecutionKey> result = new ArrayList<>();
    facade.getMojoExecutionMapping().forEach((key, executions) -> {
      if(notCovered(executions) && LifecycleMappingFactory.isInterestingPhase(key.lifecyclePhase())) {
        result.add(key);
      }
    });
    return result;
  }

  private static boolean notCovered(List<IPluginExecutionMetadata> executions) {
    if(executions == null || executions.isEmpty()) {
      return true;
    }
    return executions.stream().allMatch(DefaultPluginExecutionMetadata.class::isInstance);
  }

  public static LifecycleMappingResult calculateLifecycleMapping(MavenProjectFacade facade) throws CoreException {
    List<MojoExecution> mojoExecutions = facade.getMojoExecutions(monitor);
    String lifecycleMappingId = facade.getConfiguration().getLifecycleMappingId();
    return LifecycleMappingFactory.calculateLifecycleMapping(facade, mojoExecutions, lifecycleMappingId, monitor);
  }
}
