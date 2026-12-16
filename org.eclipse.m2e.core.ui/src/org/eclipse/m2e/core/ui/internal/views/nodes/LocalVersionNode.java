/*******************************************************************************
 * Copyright (c) 2026 Aleksandar Kurtakov and others.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/

package org.eclipse.m2e.core.ui.internal.views.nodes;

import java.io.File;
import java.util.Arrays;
import java.util.Comparator;

import org.eclipse.core.runtime.IAdaptable;
import org.eclipse.swt.graphics.Image;

import org.eclipse.aether.artifact.Artifact;
import org.eclipse.aether.artifact.DefaultArtifact;

import org.eclipse.m2e.core.embedder.ArtifactKey;
import org.eclipse.m2e.core.ui.internal.MavenImages;


/**
 * A version folder of the local repository; its children are the files of that version.
 */
public record LocalVersionNode(File dir, String groupId, String artifactId, String version)
    implements IMavenRepositoryNode, IArtifactNode, IAdaptable {

  @Override
  public Object[] getChildren() {
    String prefix = artifactId + "-" + version; //$NON-NLS-1$
    File[] files = dir.listFiles(f -> f.isFile() && f.getName().startsWith(prefix)
        && !f.getName().matches(".*\\.(sha1|sha256|sha512|md5|asc|lastUpdated)")); //$NON-NLS-1$
    return files == null ? new Object[0]
        : Arrays.stream(files).sorted(Comparator.comparing(File::getName)).map(f -> new LocalFileNode(f, this))
            .toArray();
  }

  @Override
  public String getName() {
    return version;
  }

  @Override
  public Image getImage() {
    boolean sources = new File(dir, artifactId + "-" + version + "-sources.jar").isFile(); //$NON-NLS-1$ //$NON-NLS-2$
    return sources ? MavenImages.IMG_VERSION_SRC : MavenImages.IMG_VERSION;
  }

  @Override
  public boolean hasChildren() {
    return true;
  }

  @Override
  public Artifact getArtifact() {
    return new DefaultArtifact(groupId, artifactId, "pom", version) //$NON-NLS-1$
        .setFile(new File(dir, artifactId + "-" + version + ".pom")); //$NON-NLS-1$ //$NON-NLS-2$
  }

  @Override
  public <T> T getAdapter(Class<T> adapter) {
    if(ArtifactKey.class.equals(adapter)) {
      return adapter.cast(new ArtifactKey(groupId, artifactId, version, null));
    }
    return null;
  }
}
