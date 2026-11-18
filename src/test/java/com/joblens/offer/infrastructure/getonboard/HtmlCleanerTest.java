package com.joblens.offer.infrastructure.getonboard;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class HtmlCleanerTest {

    @Test
    void clean_brTags_becomeLineBreaks() {
        assertThat(HtmlCleaner.clean("Línea 1<br>Línea 2<br/>Línea 3"))
                .isEqualTo("Línea 1\nLínea 2\nLínea 3");
    }

    @Test
    void clean_paragraphs_endWithLineBreak() {
        assertThat(HtmlCleaner.clean("<p>Primer párrafo.</p><p>Segundo párrafo.</p>"))
                .isEqualTo("Primer párrafo.\nSegundo párrafo.");
    }

    @Test
    void clean_listItems_startWithDashOnTheirOwnLine() {
        assertThat(HtmlCleaner.clean("Requisitos:<ul>\n  <li>Java</li>\n  <li>Spring Boot</li>\n</ul>Fin"))
                .isEqualTo("Requisitos:\n- Java\n- Spring Boot\nFin");
    }

    @ParameterizedTest
    @ValueSource(strings = {"h1", "h2", "h3", "h4", "h5", "h6"})
    void clean_heading_endsWithLineBreak(String tag) {
        assertThat(HtmlCleaner.clean("<" + tag + ">Beneficios</" + tag + ">Seguro de salud"))
                .isEqualTo("Beneficios\nSeguro de salud");
    }

    @Test
    void clean_entities_areDecoded() {
        assertThat(HtmlCleaner.clean("<p>Java &amp; Kotlin &lt;3 &quot;remoto&quot; &aacute;gil&nbsp;100%</p>"))
                .isEqualTo("Java & Kotlin <3 \"remoto\" ágil 100%");
    }

    @Test
    void clean_nestedTags_keepOnlyTheirText() {
        assertThat(HtmlCleaner.clean("<div><p>Stack: <strong><em>Java</em></strong> y <a href=\"#\">Spring</a></p>"
                + "<ul><li><p>Docker</p></li></ul></div>"))
                .isEqualTo("Stack: Java y Spring\n- Docker");
    }

    @Test
    void clean_consecutiveDivs_eachOnItsOwnLine() {
        assertThat(HtmlCleaner.clean("<div>Primero.</div><div>Segundo.</div><div>Tercero.</div>"))
                .isEqualTo("Primero.\nSegundo.\nTercero.");
    }

    @Test
    void clean_divWithStrong_keepsTextOnOneLine() {
        assertThat(HtmlCleaner.clean("<div>Stack: <strong>Java</strong> y Spring</div><div>Remoto</div>"))
                .isEqualTo("Stack: Java y Spring\nRemoto");
    }

    @Test
    void clean_divsWithOnlyBr_leaveAtMostOneBlankLine() {
        assertThat(HtmlCleaner.clean("<div>Arriba</div><div><br></div><div><br></div><div>Abajo</div>"))
                .isEqualTo("Arriba\n\nAbajo");
    }

    @Test
    void clean_nestedDivs_doNotAddBlankLines() {
        assertThat(HtmlCleaner.clean("<div><div>Uno</div><div><div>Dos</div></div></div><div>Tres</div>"))
                .isEqualTo("Uno\nDos\nTres");
    }

    @Test
    void clean_divsMixedWithParagraphsAndListItems_breakLinesOnce() {
        assertThat(HtmlCleaner.clean("<div>Intro</div><div><p>Párrafo</p><ul><li>Java</li><li>Docker</li></ul></div>"
                + "<p>Otro párrafo</p><div>Cierre</div>"))
                .isEqualTo("Intro\nPárrafo\n- Java\n- Docker\nOtro párrafo\nCierre");
    }

    @Test
    void clean_repeatedBlankLines_collapseToOne() {
        assertThat(HtmlCleaner.clean("<p>Arriba</p><p></p><p>&nbsp;</p><br><br><br><p>Abajo</p>"))
                .isEqualTo("Arriba\n\nAbajo");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " \n\t ")
    void clean_nullOrBlank_returnsEmptyString(String html) {
        assertThat(HtmlCleaner.clean(html)).isEmpty();
    }
}
