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

import java.io.File;
import java.util.Set;

import javax.inject.Singleton;

import org.apache.maven.project.MavenProject;
import org.apache.maven.project.artifact.DefaultProjectArtifactsCache;

import org.eclipse.m2e.core.embedder.ArtifactKey;


/**
 * Maven's cache of a project's resolved dependencies, emptied for a project when m2e refreshes it.
 * <p>
 * {@link DefaultProjectArtifactsCache} also keeps failed resolutions: a later request with the same key throws the
 * stored exception again without resolving. That is harmless for a command-line build, which starts with an empty
 * cache, but m2e keeps one container for the whole workspace session. Without this, a dependency that failed to
 * resolve (for example a module that was not yet imported into the workspace) went on failing in every later mojo
 * execution that needed dependency resolution, until Eclipse was restarted, even after the module was imported and
 * the dependent project was updated.
 */
@Singleton
@SuppressWarnings("synthetic-access")
public class EclipseProjectArtifactsCache extends DefaultProjectArtifactsCache implements IManagedCache {

  private final ProjectCachePlunger<Key> plunger = new ProjectCachePlunger<>() {
    @Override
    protected void flush(Key cacheKey) {
      cache.remove(cacheKey);
    }
  };

  @Override
  public void register(MavenProject project, Key cacheKey, CacheRecord cacheRecord) {
    plunger.register(project, cacheKey);
  }

  @Override
  public Set<File> removeProject(File pom, ArtifactKey mavenProject, boolean forceDependencyUpdate) {
    return plunger.removeProject(pom, forceDependencyUpdate);
  }

  @Override
  public void flush() {
    super.flush();
    plunger.flush();
  }
}
