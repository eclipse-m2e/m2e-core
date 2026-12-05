/********************************************************************************
 * Copyright (c) 2026, 2026 Hannes Wellmann and others
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * https://www.eclipse.org/legal/epl-2.0.
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *   Hannes Wellmann - initial API and implementation
 ********************************************************************************/

package org.eclipse.m2e.pde.connector;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResourceChangeEvent;
import org.eclipse.core.resources.IResourceChangeListener;
import org.eclipse.core.resources.IResourceDelta;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IPath;
import org.eclipse.m2e.core.MavenPlugin;
import org.eclipse.m2e.core.internal.IMavenConstants;
import org.eclipse.m2e.core.project.IMavenProjectFacade;
import org.eclipse.m2e.core.project.IMavenProjectRegistry;
import org.eclipse.m2e.core.project.MavenUpdateRequest;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

@Component(service = IResourceChangeListener.class)
public class PDEProjectMetadataChangedListener implements IResourceChangeListener {

	@Reference
	IMavenProjectRegistry mavenProjectRegistry;

	private record PDEProjectConfiguration(IPath metadataFile, String expectedNature, Set<String> mavenPackagings) {
	}

	private static final List<PDEProjectConfiguration> PDE_PROJECTS = List.of(
			new PDEProjectConfiguration(PDEProjectHelper.MANIFEST_PATH, PDEProjectHelper.PDE_PLUGIN_NATURE,
					Set.of("eclipse-plugin", "eclipse-test-plugin")),
			new PDEProjectConfiguration(PDEProjectHelper.FEATURE_XML_PATH, PDEProjectHelper.PDE_FEATURE_NATURE,
					Set.of("eclipse-feature")));

	@Override
	public void resourceChanged(IResourceChangeEvent event) {
		IResourceDelta[] projectChanges = event.getDelta().getAffectedChildren(IResourceDelta.CHANGED);
		List<IProject> changedPOMs = new ArrayList<>();
		for (IResourceDelta projectChange : projectChanges) {

			for (PDEProjectConfiguration pdeProject : PDE_PROJECTS) {
				IResourceDelta metadataDelta = projectChange.findMember(pdeProject.metadataFile());
				if (metadataDelta != null) {
					if (metadataDelta.getKind() == IResourceDelta.CHANGED) { // The PDE metadata file changed
						IProject project = projectChange.getResource().getProject();
						if (isPDEProjectWithDedicatedMavenPOM(project, pdeProject.expectedNature())) {
							IMavenProjectFacade mavenProject = mavenProjectRegistry.getProject(project);
							var packaging = Optional.ofNullable(mavenProject).map(IMavenProjectFacade::getPackaging);
							if (packaging.filter(pdeProject.mavenPackagings()::contains).isPresent()) {
								// The packaging indicates a tycho project, so a PDE Plugin project
								// (and not e.g. a Maven project configured with the connector for the
								// bnd-maven-plugin or maven-bundle-plugin)
								changedPOMs.add(project);
							}
						}
					}
					break; // PDE projects have only either one of all PDE meta-data files
				}
			}
		}
		if (!changedPOMs.isEmpty()) {
			// Clear the caches of all Maven plugins to discard any cached values.
			// For example the tycho-packaging-plugin goals validate-version and validate-id
			// read a Plug-in project's MANIFEST.MF only once and cache it's parsed content.
			// Not discarding the cache leads to false failures about not real version or id
			// inconsistencies.
			boolean forceDependencyUpdate = true; // Required to clear all caches
			boolean offline = true; // Because this only aims at clearing the caches, there is no need in refreshing
									// snapshots from servers
			MavenUpdateRequest request = new MavenUpdateRequest(changedPOMs, offline, forceDependencyUpdate);
			mavenProjectRegistry.refresh(request);
		}
	}

	@SuppressWarnings("restriction")
	private static boolean isPDEProjectWithDedicatedMavenPOM(IProject project, String pdeNature) {
		try {
			return MavenPlugin.isMavenProject(project) && project.hasNature(pdeNature)
					&& project.getFile(IMavenConstants.POM_FILE_NAME).exists();
		} catch (CoreException e) { // not expected
			return false;
		}
	}

}
