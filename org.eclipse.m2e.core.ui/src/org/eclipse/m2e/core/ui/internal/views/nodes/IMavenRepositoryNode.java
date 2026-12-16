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

import org.eclipse.swt.graphics.Image;


/**
 * MavenRepositoryRootNode
 *
 * @author dyocum
 */
public interface IMavenRepositoryNode {

  Object[] getChildren();

  String getName();

  Image getImage();

  boolean hasChildren();

  default boolean isUpdating() {
    return false;
  }
}
