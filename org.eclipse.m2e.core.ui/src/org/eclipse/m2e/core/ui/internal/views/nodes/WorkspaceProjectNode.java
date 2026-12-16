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

import org.eclipse.core.runtime.IAdaptable;
import org.eclipse.swt.graphics.Image;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.ide.IDE;

import org.eclipse.aether.artifact.Artifact;
import org.eclipse.aether.artifact.DefaultArtifact;

import org.eclipse.m2e.core.embedder.ArtifactKey;


/**
 * A Maven project of the workspace.
 */
public record WorkspaceProjectNode(ArtifactKey key, String projectName)
    implements IMavenRepositoryNode, IArtifactNode, IAdaptable {

  @Override
  public Object[] getChildren() {
    return new Object[0];
  }

  @Override
  public String getName() {
    return key.groupId() + ":" + key.artifactId() + ":" + key.version() + "  [" + projectName + "]"; //$NON-NLS-1$ //$NON-NLS-2$ //$NON-NLS-3$ //$NON-NLS-4$
  }

  @Override
  public Image getImage() {
    return PlatformUI.getWorkbench().getSharedImages().getImage(IDE.SharedImages.IMG_OBJ_PROJECT);
  }

  @Override
  public boolean hasChildren() {
    return false;
  }

  @Override
  public Artifact getArtifact() {
    return new DefaultArtifact(key.groupId(), key.artifactId(), "pom", key.version()); //$NON-NLS-1$
  }

  @Override
  public <T> T getAdapter(Class<T> adapter) {
    if(ArtifactKey.class.equals(adapter)) {
      return adapter.cast(key);
    }
    return null;
  }
}
