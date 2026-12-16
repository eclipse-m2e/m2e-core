/*******************************************************************************
 * Copyright (c) 2008-2010 Sonatype, Inc.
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

package org.eclipse.m2e.core.ui.internal.views.nodes;

import java.util.Comparator;

import org.eclipse.m2e.core.MavenPlugin;
import org.eclipse.m2e.core.ui.internal.Messages;


/**
 * WorkspaceRepositoryNode
 *
 * @author igor
 */
public class WorkspaceRepositoryNode extends RepositoryNode {

  public WorkspaceRepositoryNode() {
    super(MavenPlugin.getRepositoryRegistry().getWorkspaceRepository());
  }

  @Override
  public String getName() {
    return Messages.WorkspaceRepositoryNode_name;
  }

  @Override
  public Object[] getChildren() {
    return MavenPlugin.getMavenProjectRegistry().getProjects().stream()
        .map(facade -> new WorkspaceProjectNode(facade.getArtifactKey(), facade.getProject().getName()))
        .sorted(Comparator.comparing(WorkspaceProjectNode::getName)).toArray();
  }

  @Override
  public boolean hasChildren() {
    return !MavenPlugin.getMavenProjectRegistry().getProjects().isEmpty();
  }

}
