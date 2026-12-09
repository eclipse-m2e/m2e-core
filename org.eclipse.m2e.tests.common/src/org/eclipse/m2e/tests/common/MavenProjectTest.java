/*******************************************************************************
 * Copyright (c) 2026 Aleksandar Kurtakov and others.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *      Aleksandar Kurtakov - initial API and implementation
 *******************************************************************************/

package org.eclipse.m2e.tests.common;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import org.junit.jupiter.api.extension.ExtendWith;


/**
 * Runs each test of the annotated class in a prepared workspace: see {@link MavenProjectTestExtension}. Tests annotated
 * with {@link RequireMavenExecutionContext} run inside a Maven execution context.
 */
@Target(TYPE)
@Retention(RUNTIME)
@Inherited
@ExtendWith(MavenExecutionContextExtension.class)
@ExtendWith(MavenProjectTestExtension.class)
public @interface MavenProjectTest {
}
