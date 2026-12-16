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

import org.eclipse.swt.graphics.Image;
import org.eclipse.ui.ISharedImages;
import org.eclipse.ui.PlatformUI;

import org.eclipse.aether.artifact.Artifact;

import org.eclipse.m2e.core.ui.internal.MavenImages;


/**
 * A file of an artifact version in the local repository; it opens the pom of that version.
 */
public record LocalFileNode(File file, LocalVersionNode version) implements IMavenRepositoryNode, IArtifactNode {

  @Override
  public Object[] getChildren() {
    return new Object[0];
  }

  @Override
  public String getName() {
    return file.getName() + "  (" + size(file.length()) + ")"; //$NON-NLS-1$ //$NON-NLS-2$
  }

  private static String size(long bytes) {
    if(bytes < 1024) {
      return bytes + " B"; //$NON-NLS-1$
    }
    if(bytes < 1024 * 1024) {
      return bytes / 1024 + " KB"; //$NON-NLS-1$
    }
    return String.format("%.1f MB", bytes / (1024.0 * 1024)); //$NON-NLS-1$
  }

  @Override
  public Image getImage() {
    String name = file.getName();
    return name.endsWith(".pom") ? MavenImages.IMG_POM //$NON-NLS-1$
        : name.endsWith(".jar") ? MavenImages.IMG_JAR //$NON-NLS-1$
            : PlatformUI.getWorkbench().getSharedImages().getImage(ISharedImages.IMG_OBJ_FILE);
  }

  @Override
  public boolean hasChildren() {
    return false;
  }

  @Override
  public Artifact getArtifact() {
    return version.getArtifact();
  }
}
