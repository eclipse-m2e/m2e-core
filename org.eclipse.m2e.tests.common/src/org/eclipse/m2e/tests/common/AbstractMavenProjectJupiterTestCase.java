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

import java.lang.reflect.Method;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.TestWatcher;


/**
 * Base class for JUnit Jupiter tests that work with Maven projects in the workspace.
 * <p>
 * Subclasses that override {@link #setUp()} or {@link #tearDown()} must annotate the override with
 * {@link BeforeEach} or {@link AfterEach} again: Jupiter does not run overridden lifecycle methods otherwise.
 */
@ExtendWith(MavenExecutionContextExtension.class)
@ExtendWith(AbstractMavenProjectJupiterTestCase.WaitForUserAfterFailure.class)
public abstract class AbstractMavenProjectJupiterTestCase extends AbstractMavenProjectTestSupport {

  /**
   * The name of the currently running test method.
   */
  protected String testName;

  @BeforeEach
  void initTestName(TestInfo testInfo) {
    testName = testInfo.getTestMethod().map(Method::getName).orElse(testInfo.getDisplayName());
  }

  @Override
  @BeforeEach
  public void setUp() throws Exception {
    super.setUp();
  }

  @Override
  @AfterEach
  public void tearDown() throws Exception {
    super.tearDown();
  }

  static class WaitForUserAfterFailure implements TestWatcher {
    @Override
    public void testFailed(ExtensionContext context, Throwable cause) {
      waitForUserAfterFailure();
    }
  }
}
