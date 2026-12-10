/*******************************************************************************
 * Copyright (c) 2023-2026 Hannes Wellmann and others
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *      Hannes Wellmann - initial API and implementation
 *******************************************************************************/
package org.eclipse.m2e.jdt.tests;

import static org.eclipse.m2e.tests.common.MavenProjectHelpers.importProject;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.monitor;
import static org.eclipse.m2e.tests.common.MavenProjectHelpers.waitForJobsToComplete;
import static org.eclipse.m2e.tests.common.WorkspaceHelpers.findErrorMarkers;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IncrementalProjectBuilder;
import org.eclipse.m2e.tests.common.MavenProjectTest;
import org.junit.jupiter.api.Test;

@MavenProjectTest
public class TransitiveDependencyResolutionTest {

	@Test
	public void resolutionOfOlderDependencyVersionsAsTransitiveDependency() throws Exception {
		IProject projectA = importProject("projects/transitiveDependencyResolution/project.a/pom.xml");
		IProject projectB = importProject("projects/transitiveDependencyResolution/project.b/pom.xml");
		// Project-A depends on junit-jupiter-api:5.7
		// Project-B depends on junit-jupiter-api:5.8 and Project-A
		// B also contains a class that references a method added to the Assertions
		// class in junit-jupiter-api 5.8.
		// The Assertions class itself already existed in 5.7

		projectA.build(IncrementalProjectBuilder.FULL_BUILD, monitor);
		projectB.build(IncrementalProjectBuilder.FULL_BUILD, monitor);
		waitForJobsToComplete();
		assertEquals(List.of(), findErrorMarkers(projectA), "Project-A has errors");
		assertEquals(List.of(), findErrorMarkers(projectB), "Project-B has errors");
	}

}
