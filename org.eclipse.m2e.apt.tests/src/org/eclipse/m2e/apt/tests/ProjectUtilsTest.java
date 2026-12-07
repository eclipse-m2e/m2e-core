/*************************************************************************************
 * Copyright (c) 2014, 2026 Red Hat, Inc. and others.
 * All rights reserved. This program and the accompanying materials 
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v10.html
 * 
 * Contributors:
 *     Red Hat, Inc. - Initial implementation.
 ************************************************************************************/

package org.eclipse.m2e.apt.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.eclipse.m2e.apt.internal.utils.ProjectUtils;
import org.junit.jupiter.api.Test;

/**
 * @author Fred Bricon
 *
 */
public class ProjectUtilsTest {

	@Test
	public void testParseCompilerArgs() {
		// @formatter:off
		List<String> compilerArgs = Arrays.asList(	"-Afoo=bar", 
													"-Abracadabra", 
													"Xman", 
													"-A", 
													"-A=",
													"-Akey=space and&#9;tab", 
													"-A bar=foo", 
													"-Atoto =titi");
		// @formatter:on

		Map<String, String> result = ProjectUtils.parseProcessorOptions(compilerArgs);
		assertNotNull(result);
		assertEquals(3, result.size(), result.toString());
		assertEquals("bar", result.get("foo"));
		assertNull(result.get("bracadabra"));
		assertTrue(result.containsKey("bracadabra"));
		assertEquals("space and&#9;tab", result.get("key"));
	}
}
