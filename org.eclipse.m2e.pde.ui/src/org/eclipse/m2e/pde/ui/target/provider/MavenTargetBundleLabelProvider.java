/*******************************************************************************
 * Copyright (c) 2018, 2026 Christoph Läubrich
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-v20.html
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *      Christoph Läubrich - initial API and implementation
 *******************************************************************************/
package org.eclipse.m2e.pde.ui.target.provider;

import org.eclipse.jface.resource.ImageDescriptor;
import org.eclipse.jface.resource.JFaceResources;
import org.eclipse.jface.resource.LocalResourceManager;
import org.eclipse.jface.resource.ResourceManager;
import org.eclipse.jface.viewers.LabelProvider;
import org.eclipse.m2e.pde.target.MavenTargetBundle;
import org.eclipse.swt.graphics.Image;

public class MavenTargetBundleLabelProvider extends LabelProvider {

	private static final ImageDescriptor WRAPPED_JAR_IMAGE = ImageDescriptor
			.createFromFile(MavenTargetBundleLabelProvider.class, "/icons/jar_obj.gif");

	private final ResourceManager resourceManager = new LocalResourceManager(JFaceResources.getResources());

	@Override
	public String getText(Object element) {
		return null;
	}

	@Override
	public Image getImage(Object element) {
		if (element instanceof MavenTargetBundle targetBundle && targetBundle.isWrapped()) {
			return resourceManager.get(WRAPPED_JAR_IMAGE);
		}
		return null;
	}

	@Override
	public void dispose() {
		super.dispose();
		resourceManager.dispose();
	}

}
