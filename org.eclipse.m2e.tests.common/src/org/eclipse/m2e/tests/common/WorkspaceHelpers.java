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
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Assertions;

import org.eclipse.core.resources.IMarker;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.IWorkspace;
import org.eclipse.core.resources.IWorkspaceRunnable;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.core.runtime.OperationCanceledException;
import org.eclipse.core.runtime.Status;

import org.codehaus.plexus.util.FileUtils;

import org.apache.maven.project.MavenProject;

import org.eclipse.m2e.core.internal.IMavenConstants;
import org.eclipse.m2e.core.internal.markers.SourceLocation;
import org.eclipse.m2e.core.project.configurator.MojoExecutionKey;


@SuppressWarnings("restriction")
public class WorkspaceHelpers {

  /**
   * How long {@link #assertMarker(String, int, String, Integer, String, IProject)} waits for an expected marker.
   */
  private static final long MARKER_TIMEOUT = TimeUnit.SECONDS.toMillis(10);

  public static String getModelId(MavenProject mavenProject) {
    return mavenProject.getGroupId() + ":" + mavenProject.getArtifactId() + ":" + mavenProject.getVersion();
  }

  public static void cleanWorkspace() throws InterruptedException, CoreException {
    Exception cause = null;
    int i;
    for(i = 0; i < 10; i++ ) {
      try {
        System.gc();
        doCleanWorkspace();
      } catch(InterruptedException | OperationCanceledException e) {
        throw e;
      } catch(Exception e) {
        cause = e;
        e.printStackTrace();
        System.out.println(i);
        Thread.sleep(6 * 1000);
        continue;
      }

      // all clear
      return;
    }

    // must be a timeout
    throw new CoreException(Status.error("Could not delete workspace resources (after " + i + " retries): "
        + Arrays.asList(ResourcesPlugin.getWorkspace().getRoot().getProjects()), cause));
  }

  private static void doCleanWorkspace() throws InterruptedException, CoreException, IOException {
    final IWorkspace workspace = ResourcesPlugin.getWorkspace();
    workspace.run((IWorkspaceRunnable) monitor -> {
      IProject[] projects = workspace.getRoot().getProjects();
      for(IProject project : projects) {
        project.delete(true, true, monitor);
      }
    }, new NullProgressMonitor());

    JobHelpers.waitForJobsToComplete(new NullProgressMonitor());

    File[] files = workspace.getRoot().getLocation().toFile().listFiles();
    if(files != null) {
      for(File file : files) {
        if(!".metadata".equals(file.getName())) {
          if(file.isDirectory()) {
            FileUtils.deleteDirectory(file);
          } else {
            Files.delete(file.toPath());
          }
        }
      }
    }
  }

  public static String toString(IMarker[] markers) {
    if(markers != null) {
      return toString(Arrays.asList(markers));
    }
    return "";
  }

  public static String toString(List<IMarker> markers) {
    return markers.stream().map(WorkspaceHelpers::toString).collect(Collectors.joining(","));
  }

  protected static String toString(IMarker marker) {
    try {
      return "Type=" + marker.getType() + ":Message=" + marker.getAttribute(IMarker.MESSAGE) + ":LineNumber="
          + marker.getAttribute(IMarker.LINE_NUMBER);
    } catch(CoreException ex) {
      if(!marker.exists()) {
        return "Deleted marker " + marker.getId();
      }
      throw new IllegalStateException(ex);
    }
  }

  public static List<IMarker> findMarkers(IProject project, int targetSeverity) throws CoreException {
    return findMarkers(project, targetSeverity, null /*withAttribute*/);
  }

  public static List<IMarker> findMarkers(IProject project, int targetSeverity, String withAttribute)
      throws CoreException {
    Set<IMarker> errors = new TreeSet<>(Comparator.<IMarker> comparingInt(o -> o.getAttribute(IMarker.LINE_NUMBER, -1))
        .thenComparing(o -> o.getAttribute(IMarker.MESSAGE, "")));
    for(IMarker marker : project.findMarkers(null /* all markers */, true /* subtypes */, IResource.DEPTH_INFINITE)) {
      int severity = marker.getAttribute(IMarker.SEVERITY, 0);
      if(targetSeverity >= 0 && severity != targetSeverity) {
        continue;
      }
      if(withAttribute != null) {
        String attribute = marker.getAttribute(withAttribute, null);
        if(attribute == null) {
          continue;
        }
      }
      errors.add(marker);
    }
    List<IMarker> result = new ArrayList<>();
    result.addAll(errors);
    return result;
  }

  public static List<IMarker> findWarningMarkers(IProject project) throws CoreException {
    return findMarkers(project, IMarker.SEVERITY_WARNING);
  }

  public static List<IMarker> findErrorMarkers(IProject project) throws CoreException {
    return findMarkers(project, IMarker.SEVERITY_ERROR);
  }

  public static void assertNoErrors(IProject project) throws CoreException {
    List<IMarker> markers = findErrorMarkers(project);
    Assertions.assertEquals(0, markers.size(), "Unexpected error markers " + toString(markers));
  }

  public static void assertNoWarnings(IProject project) throws CoreException {
    List<IMarker> markers = findWarningMarkers(project);
    Assertions.assertEquals(0, markers.size(), "Unexpected warning markers " + toString(markers));
  }

  public static IMarker assertErrorMarker(String type, String message, Integer lineNumber, String resourceRelativePath,
      IProject project) throws Exception {
    return assertMarker(type, IMarker.SEVERITY_ERROR, message, lineNumber, resourceRelativePath, project);
  }

  public static IMarker assertWarningMarker(String type, String message, Integer lineNumber,
      String resourceRelativePath, IProject project) throws Exception {
    return assertMarker(type, IMarker.SEVERITY_WARNING, message, lineNumber, resourceRelativePath, project);
  }

  private static IMarker findMarker(String type, String message, Integer lineNumber, String resourceRelativePath,
      List<IMarker> markers) throws Exception {
    for(IMarker marker : markers) {
      if(type != null && !type.equals(marker.getType())) {
        continue;
      }
      if(message != null && !marker.getAttribute(IMarker.MESSAGE, "").startsWith(message)) {
        continue;
      }
      if(lineNumber != null && !lineNumber.equals(marker.getAttribute(IMarker.LINE_NUMBER))) {
        continue;
      }
      if(type != null && type.startsWith(IMavenConstants.MARKER_ID)) {
        Assertions.assertEquals(false, marker.getAttribute(IMarker.TRANSIENT),
            "Marker not persistent:" + toString(marker));
      }

      if(resourceRelativePath == null) {
        resourceRelativePath = "";
      }
      Assertions.assertEquals(resourceRelativePath, marker.getResource().getProjectRelativePath().toString(),
          "Marker not on the expected resource:" + toString(marker));

      return marker;
    }
    return null;
  }

  public static IMarker assertErrorMarker(String type, String message, Integer lineNumber, IProject project)
      throws Exception {
    return assertMarker(type, IMarker.SEVERITY_ERROR, message, lineNumber, "pom.xml", project);
  }

  public static IMarker assertWarningMarker(String type, String message, Integer lineNumber, IProject project)
      throws Exception {
    return assertMarker(type, IMarker.SEVERITY_WARNING, message, lineNumber, "pom.xml", project);
  }

  public static IMarker assertMarker(String type, int severity, String message, Integer lineNumber,
      String resourceRelativePath, IProject project) throws Exception {
    // markers are often deleted and created again by background jobs, so a marker can disappear while it is looked at
    // and the expected one can (re)appear late
    long deadline = System.currentTimeMillis() + MARKER_TIMEOUT;
    while(true) {
      List<IMarker> markers = findMarkers(project, severity);
      try {
        IMarker marker = findMarker(type, message, lineNumber, resourceRelativePath, markers);
        if(marker != null) {
          Assertions.assertTrue(marker.isSubtypeOf(IMarker.PROBLEM),
              "Marker type " + type + " is not a subtype of " + IMarker.PROBLEM);
          return marker;
        }
        if(System.currentTimeMillis() > deadline) {
          Assertions.fail("Expected marker not found. Found " + (markers.isEmpty() ? "no markers" : "markers :")
              + toString(markers));
        }
      } catch(CoreException ex) {
        // a marker was deleted while it was looked at
        if(System.currentTimeMillis() > deadline) {
          throw ex;
        }
      }
      // callers already waited for the jobs that create the markers, only bridge the time until a marker is recreated
      Thread.sleep(100);
    }
  }

  public static void assertLifecycleIdErrorMarkerAttributes(IProject project, String lifecycleId) throws CoreException {
    List<IMarker> errorMarkers = WorkspaceHelpers.findErrorMarkers(project);
    Assertions.assertNotNull(errorMarkers);
    Assertions.assertEquals(1, errorMarkers.size(), WorkspaceHelpers.toString(errorMarkers));
    assertLifecycleIdErrorMarkerAttributes(errorMarkers.get(0), lifecycleId);
  }

  public static void assertConfiguratorErrorMarkerAttributes(IProject project, String configuratorId)
      throws CoreException {
    List<IMarker> errorMarkers = WorkspaceHelpers.findErrorMarkers(project);
    Assertions.assertNotNull(errorMarkers);
    Assertions.assertEquals(1, errorMarkers.size(), WorkspaceHelpers.toString(errorMarkers));
    assertConfiguratorErrorMarkerAttributes(errorMarkers.get(0), configuratorId);
  }

  public static void assertLifecycleIdErrorMarkerAttributes(IMarker marker, String lifecycleId) {
    Assertions.assertEquals(IMavenConstants.EDITOR_HINT_UNKNOWN_LIFECYCLE_ID,
        marker.getAttribute(IMavenConstants.MARKER_ATTR_EDITOR_HINT, null), "Marker's editor hint");
    Assertions.assertEquals(lifecycleId,
        marker.getAttribute(IMavenConstants.MARKER_ATTR_LIFECYCLE_PHASE, null), "Marker's lifecycle");
  }

  public static void assertConfiguratorErrorMarkerAttributes(IMarker marker, String configuratorId) {
    Assertions.assertEquals(IMavenConstants.EDITOR_HINT_MISSING_CONFIGURATOR,
        marker.getAttribute(IMavenConstants.MARKER_ATTR_EDITOR_HINT, null), "Marker's editor hint");
    Assertions.assertEquals(configuratorId,
        marker.getAttribute(IMavenConstants.MARKER_ATTR_CONFIGURATOR_ID, null), "Marker's ConfiguratorID");
  }

  public static void assertErrorMarkerAttributes(IMarker marker, MojoExecutionKey mojoExecution) {
    Assertions.assertEquals(IMavenConstants.EDITOR_HINT_NOT_COVERED_MOJO_EXECUTION,
        marker.getAttribute(IMavenConstants.MARKER_ATTR_EDITOR_HINT, null));
    //TODO what parameters are important here for the hints?
    Assertions.assertEquals(mojoExecution.groupId(),
        marker.getAttribute(IMavenConstants.MARKER_ATTR_GROUP_ID, null), "Marker's groupID");
    Assertions.assertEquals(mojoExecution.artifactId(),
        marker.getAttribute(IMavenConstants.MARKER_ATTR_ARTIFACT_ID, null), "Marker's artifactId");
    Assertions.assertEquals(mojoExecution.executionId(),
        marker.getAttribute(IMavenConstants.MARKER_ATTR_EXECUTION_ID, null), "Marker's executionId");
    Assertions.assertEquals(mojoExecution.goal(),
        marker.getAttribute(IMavenConstants.MARKER_ATTR_GOAL, null), "Marker's goal");
    Assertions.assertEquals(mojoExecution.version(),
        marker.getAttribute(IMavenConstants.MARKER_ATTR_VERSION, null), "Marker's version");
    Assertions.assertEquals(mojoExecution.lifecyclePhase(),
        marker.getAttribute(IMavenConstants.MARKER_ATTR_LIFECYCLE_PHASE, null), "Marker's lifecyclePhase");
  }

  public static void assertMarkerLocation(SourceLocation markerLocation, IMarker marker) throws CoreException {
    Assertions.assertEquals(markerLocation.getLineNumber(), marker.getAttribute(IMarker.LINE_NUMBER),
        "Wrong line number");
    Assertions.assertEquals(markerLocation.getColumnStart(),
        marker.getAttribute(IMavenConstants.MARKER_COLUMN_START), "Wrong column start");
    Assertions.assertEquals(markerLocation.getColumnEnd(),
        marker.getAttribute(IMavenConstants.MARKER_COLUMN_END), "Wrong column end");

    markerLocation = markerLocation.getLinkedLocation();
    if(markerLocation == null) {
      return;
    }

    Assertions.assertEquals(markerLocation.getResourcePath(),
        marker.getAttribute(IMavenConstants.MARKER_CAUSE_RESOURCE_PATH), "Wrong cause resource path");
    Assertions.assertEquals(markerLocation.getResourceId(),
        marker.getAttribute(IMavenConstants.MARKER_CAUSE_RESOURCE_ID), "Wrong cause resource id");
    Assertions.assertEquals(markerLocation.getLineNumber(),
        marker.getAttribute(IMavenConstants.MARKER_CAUSE_LINE_NUMBER), "Wrong cause line number");
    Assertions.assertEquals(markerLocation.getColumnStart(),
        marker.getAttribute(IMavenConstants.MARKER_CAUSE_COLUMN_START), "Wrong cause column start");
    Assertions.assertEquals(markerLocation.getColumnEnd(),
        marker.getAttribute(IMavenConstants.MARKER_CAUSE_COLUMN_END), "Wrong cause column end");
  }
}
