/*******************************************************************************
 * Copyright (c) 2008-2026 Sonatype, Inc.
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

package org.eclipse.m2e.tests.common;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.rules.TestName;
import org.junit.rules.TestWatcher;
import org.junit.runner.Description;
import org.junit.runner.RunWith;


/**
 * Base class for JUnit 4 tests that work with Maven projects in the workspace. Jupiter tests extend
 * {@link AbstractMavenProjectJupiterTestCase} instead.
 */
@RunWith(MavenTestRunner.class)
public abstract class AbstractMavenProjectTestCase extends AbstractMavenProjectTestSupport {

  @Rule
  public TestName name = new TestName();

  @Rule(order = Integer.MIN_VALUE)
  public TestWatcher watchman = new TestWatcher() {
    @Override
    protected void failed(Throwable e, Description description) {
      waitForUserAfterFailure();
    }
  };

  @Override
  @Before
  public void setUp() throws Exception {
    super.setUp();
  }

  @Override
  @After
  public void tearDown() throws Exception {
    super.tearDown();
  }
}
