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

import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.InvocationInterceptor;
import org.junit.jupiter.api.extension.ReflectiveInvocationContext;

import org.eclipse.core.runtime.NullProgressMonitor;

import org.eclipse.m2e.core.MavenPlugin;


/**
 * Jupiter counterpart of {@link MavenTestRunner}: runs test methods annotated with
 * {@link RequireMavenExecutionContext}, or declared in a class annotated with it, inside a Maven execution context.
 */
public class MavenExecutionContextExtension implements InvocationInterceptor {

  @Override
  public void interceptTestMethod(Invocation<Void> invocation, ReflectiveInvocationContext<Method> invocationContext,
      ExtensionContext extensionContext) throws Throwable {
    intercept(invocation, extensionContext);
  }

  @Override
  public void interceptTestTemplateMethod(Invocation<Void> invocation,
      ReflectiveInvocationContext<Method> invocationContext, ExtensionContext extensionContext) throws Throwable {
    intercept(invocation, extensionContext);
  }

  private static void intercept(Invocation<Void> invocation, ExtensionContext extensionContext) throws Throwable {
    if(!requiresMavenExecutionContext(extensionContext)) {
      invocation.proceed();
      return;
    }
    Throwable throwable = MavenPlugin.getMaven().createExecutionContext().execute((c, m) -> {
      try {
        invocation.proceed();
      } catch(Throwable ex) {
        return ex;
      }
      return null;
    }, new NullProgressMonitor());
    if(throwable != null) {
      throw throwable;
    }
  }

  private static boolean requiresMavenExecutionContext(ExtensionContext context) {
    RequireMavenExecutionContext annotation = context.getRequiredTestMethod()
        .getAnnotation(RequireMavenExecutionContext.class);
    for(Class<?> type = context.getRequiredTestClass(); annotation == null && type != null; type = type
        .getSuperclass()) {
      annotation = type.getAnnotation(RequireMavenExecutionContext.class);
    }
    return annotation != null && annotation.require();
  }
}
