/*******************************************************************************
 * Copyright (c) 2022, 2026 Christoph Läubrich and others
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * https://www.eclipse.org/legal/epl-2.0.
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *   Christoph Läubrich - initial API and implementation
 *******************************************************************************/
package org.eclipse.m2e.pde.connector;

import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.m2e.core.project.configurator.AbstractCustomizableLifecycleMapping;
import org.eclipse.m2e.core.project.configurator.ProjectConfigurationRequest;

public class TychoLifecycleMapping extends AbstractCustomizableLifecycleMapping {

	@Override
	public void configure(ProjectConfigurationRequest request, IProgressMonitor monitor) throws CoreException {
		// For PDE Plug-in and Feature projects (which are the ones built by Tycho), the
		// workspace configuration is usually already suitable and the Maven
		// configuration is derived from that configuration and not the other way round.
		// So there is nothing specially to do.
		super.configure(request, monitor);
	}
}
