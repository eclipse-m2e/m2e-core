/*******************************************************************************
 * Copyright (c) 2008 Sonatype, Inc.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/

package org.eclipse.m2e.core.ui.internal.util;

import java.util.List;
import java.util.Properties;

import org.eclipse.jface.fieldassist.ContentProposalAdapter;
import org.eclipse.jface.fieldassist.ControlDecoration;
import org.eclipse.jface.fieldassist.FieldDecoration;
import org.eclipse.jface.fieldassist.FieldDecorationRegistry;
import org.eclipse.jface.fieldassist.IContentProposal;
import org.eclipse.jface.fieldassist.IContentProposalProvider;
import org.eclipse.jface.fieldassist.TextContentAdapter;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Text;
import org.eclipse.ui.IWorkbenchCommandConstants;
import org.eclipse.ui.fieldassist.ContentAssistCommandAdapter;

import org.apache.maven.project.MavenProject;


/**
 * Provides content assist for version fields: the version properties of a Maven project.
 *
 * @author rgould
 */
public class ProposalUtil {

  static final class TextProposal implements IContentProposal {
    private final String text;

    TextProposal(String text) {
      this.text = text;
    }

    @Override
    public int getCursorPosition() {
      return text.length();
    }

    @Override
    public String getContent() {
      return text;
    }

    @Override
    public String getLabel() {
      return text;
    }

    @Override
    public String getDescription() {
      return null;
    }
  }

  /**
   * Proposes the properties of the given project whose name ends with <code>Version</code> or <code>.version</code>.
   * Does nothing when there is no project.
   */
  public static void addVersionProposal(final MavenProject mp, final Text versionText) {
    if(mp == null) {
      return;
    }
    FieldDecoration fieldDecoration = FieldDecorationRegistry.getDefault()
        .getFieldDecoration(FieldDecorationRegistry.DEC_CONTENT_PROPOSAL);
    ControlDecoration decoration = new ControlDecoration(versionText, SWT.LEFT | SWT.TOP);
    decoration.setShowOnlyOnFocus(true);
    decoration.setDescriptionText(fieldDecoration.getDescription());
    decoration.setImage(fieldDecoration.getImage());

    IContentProposalProvider proposalProvider = (contents, position) -> {
      String start = contents.length() > position ? contents.substring(0, position) : contents;
      return versionProperties(mp).stream().filter(text -> text.startsWith(start)).map(TextProposal::new)
          .toArray(IContentProposal[]::new);
    };

    ContentAssistCommandAdapter adapter = new ContentAssistCommandAdapter(versionText, new TextContentAdapter(),
        proposalProvider, IWorkbenchCommandConstants.EDIT_CONTENT_ASSIST, null);
    adapter.setProposalAcceptanceStyle(ContentProposalAdapter.PROPOSAL_REPLACE);
    adapter.setPopupSize(new Point(250, 120));
  }

  private static List<String> versionProperties(MavenProject mp) {
    Properties props = mp.getProperties();
    if(props == null) {
      return List.of();
    }
    return props.keySet().stream().map(Object::toString)
        .filter(name -> name.endsWith("Version") || name.endsWith(".version")) //$NON-NLS-1$//$NON-NLS-2$
        .sorted().map(name -> "${" + name + "}") //$NON-NLS-1$//$NON-NLS-2$
        .toList();
  }

}
