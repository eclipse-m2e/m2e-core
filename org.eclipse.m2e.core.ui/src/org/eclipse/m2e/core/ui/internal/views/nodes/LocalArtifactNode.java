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
import java.util.Comparator;

import org.eclipse.swt.graphics.Image;

import org.apache.maven.artifact.versioning.ComparableVersion;

import org.eclipse.m2e.core.ui.internal.MavenImages;


/**
 * An artifactId folder of the local repository; its children are the versions, newest first.
 */
public record LocalArtifactNode(File dir, String groupId, String artifactId) implements IMavenRepositoryNode {

  @Override
  public Object[] getChildren() {
    return LocalFolderNode.subfolders(dir).stream()
        .filter(version -> new File(version, artifactId + "-" + version.getName() + ".pom").isFile()) //$NON-NLS-1$ //$NON-NLS-2$
        .sorted(Comparator.comparing((File version) -> new ComparableVersion(version.getName())).reversed())
        .map(version -> new LocalVersionNode(version, groupId, artifactId, version.getName())).toArray();
  }

  @Override
  public String getName() {
    return artifactId;
  }

  @Override
  public Image getImage() {
    return MavenImages.IMG_JAR;
  }

  @Override
  public boolean hasChildren() {
    return true;
  }
}
