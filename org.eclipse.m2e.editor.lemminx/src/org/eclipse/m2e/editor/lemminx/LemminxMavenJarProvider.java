/*******************************************************************************
 * Copyright (c) 2026-2026 Hannes Wellmann and others.
 *
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/
package org.eclipse.m2e.editor.lemminx;

import java.io.File;
import java.util.List;
import java.util.Optional;

import org.eclipse.core.runtime.FileLocator;
import org.eclipse.wildwebdeveloper.xml.LemminxClasspathExtensionProvider;
import org.osgi.framework.FrameworkUtil;

public class LemminxMavenJarProvider implements LemminxClasspathExtensionProvider {

	@Override
	public List<File> get() {
		List<Class<?>> bundleClasses = List.of( // list any class from relevant bundles
				// Use a class without 'dependencies' because in OSGi the bundle has none.
				org.eclipse.lemminx.extensions.maven.DOMConstants.class //
		);
		return bundleClasses.stream().map(FrameworkUtil::getBundle).map(FileLocator::getBundleFileLocation)
				.flatMap(Optional::stream).toList();
	}

}
