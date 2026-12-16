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
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.eclipse.swt.graphics.Image;
import org.eclipse.ui.ISharedImages;
import org.eclipse.ui.PlatformUI;


/**
 * A groupId folder of the local repository. A chain of folders with one subfolder each is shown as one node, e.g.
 * <code>org.apache</code>.
 *
 * @param dir the folder
 * @param groupId the groupId the folder stands for
 * @param name the label: the folders of the chain, separated by dots
 */
public record LocalFolderNode(File dir, String groupId, String name) implements IMavenRepositoryNode {

  /**
   * @return the nodes for the subfolders of a local repository folder
   * @param groupId the groupId <code>dir</code> stands for, or <code>null</code> for the repository root
   */
  static Object[] children(File dir, String groupId) {
    List<Object> children = new ArrayList<>();
    for(File child : subfolders(dir)) {
      String childGroupId = groupId == null ? child.getName() : groupId + "." + child.getName(); //$NON-NLS-1$
      if(groupId != null && isArtifactFolder(child)) {
        children.add(new LocalArtifactNode(child, groupId, child.getName()));
        continue;
      }
      // follow a chain of single subfolders: org/apache/commons becomes org.apache.commons
      File folder = child;
      String name = child.getName();
      List<File> next = subfolders(folder);
      while(next.size() == 1 && !isArtifactFolder(next.get(0))) {
        folder = next.get(0);
        name += "." + folder.getName(); //$NON-NLS-1$
        childGroupId += "." + folder.getName(); //$NON-NLS-1$
        next = subfolders(folder);
      }
      children.add(new LocalFolderNode(folder, childGroupId, name));
    }
    return children.toArray();
  }

  /**
   * @return the subfolders, without hidden ones such as <code>.cache</code> and <code>.locks</code>, sorted by name
   */
  static List<File> subfolders(File dir) {
    List<File> result = new ArrayList<>();
    try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir.toPath(), Files::isDirectory)) {
      for(Path path : stream) {
        if(!path.getFileName().toString().startsWith(".")) { //$NON-NLS-1$
          result.add(path.toFile());
        }
      }
    } catch(IOException ex) {
      // an unreadable folder has no children
    }
    result.sort(Comparator.comparing(File::getName));
    return result;
  }

  /**
   * @return whether the folder is an artifactId folder: a subfolder is a version holding
   *         <code>&lt;artifactId&gt;-&lt;version&gt;.pom</code>
   */
  static boolean isArtifactFolder(File dir) {
    try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir.toPath(), Files::isDirectory)) {
      for(Path version : stream) {
        String versionName = version.getFileName().toString();
        if(Files.isRegularFile(version.resolve(dir.getName() + "-" + versionName + ".pom"))) { //$NON-NLS-1$ //$NON-NLS-2$
          return true;
        }
      }
    } catch(IOException ex) {
      // not readable, so not an artifact
    }
    return false;
  }

  @Override
  public Object[] getChildren() {
    return children(dir, groupId);
  }

  @Override
  public String getName() {
    return name;
  }

  @Override
  public Image getImage() {
    return PlatformUI.getWorkbench().getSharedImages().getImage(ISharedImages.IMG_OBJ_FOLDER);
  }

  @Override
  public boolean hasChildren() {
    return true;
  }
}
