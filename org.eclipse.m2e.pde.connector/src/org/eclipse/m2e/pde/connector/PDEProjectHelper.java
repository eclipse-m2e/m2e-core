/*******************************************************************************
 * Copyright (c) 2011, 2026 Sonatype, Inc. and others
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * https://www.eclipse.org/legal/epl-2.0.
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *   Sonatype, Inc. - initial API and implementation
 *******************************************************************************/
package org.eclipse.m2e.pde.connector;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.stream.Stream;

import org.eclipse.core.resources.ICommand;
import org.eclipse.core.resources.IContainer;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IProjectDescription;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IPath;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.m2e.core.project.configurator.AbstractProjectConfigurator;
import org.eclipse.pde.core.project.IBundleProjectDescription;

public class PDEProjectHelper {

	private static final String PDE_PLUGIN_NATURE = IBundleProjectDescription.PLUGIN_NATURE;
	private static final String PDE_FEATURE_NATURE = "org.eclipse.pde.FeatureNature";

	private PDEProjectHelper() {
	}

	static void addPDENature(IProject project, IPath manifestPath, IProgressMonitor monitor) throws CoreException {
		AbstractProjectConfigurator.addNature(project, PDE_PLUGIN_NATURE, monitor);
		IProjectDescription description = project.getDescription();
		Stream<ICommand> builders = Arrays.stream(description.getBuildSpec())
				.filter(b -> !b.getBuilderName().startsWith("org.eclipse.pde."));
		description.setBuildSpec(builders.toArray(ICommand[]::new));
		project.setDescription(description, monitor);

		setManifestLocaton(project, manifestPath, monitor);
	}

	@SuppressWarnings("restriction")
	private static void setManifestLocaton(IProject project, IPath manifestPath, IProgressMonitor monitor)
			throws CoreException {
		IContainer bundleRoot = null; // in case of configuration update, reset to the default value
		if (manifestPath != null) {
			IFile manifest;
			if (manifestPath.toFile().toPath().endsWith("META-INF")) {
				manifest = project.getFolder(manifestPath).getFile("MANIFEST.MF");
			} else if (manifestPath.toFile().toPath().endsWith(Path.of("META-INF", "MANIFEST.MF"))) {
				manifest = project.getFile(manifestPath);
			} else {
				return;
			}
			manifest.refreshLocal(IResource.DEPTH_ZERO, monitor);
			bundleRoot = manifest.getParent().getParent();
		}
		org.eclipse.pde.internal.core.project.PDEProject.setBundleRoot(project, bundleRoot);
	}

}
