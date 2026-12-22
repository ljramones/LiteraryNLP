/**
 * Optional BurrToken adapter: exact language-model token counts and token-budgeted evidence packets.
 *
 * <p>Three kinds of position are kept apart throughout:
 * <ul>
 *   <li><b>Document offsets</b> ({@code source.Citation}): UTF-16, code-point and UTF-8 spans of a paragraph, the
 *       library's evidence anchors;</li>
 *   <li><b>Linguistic tokens</b> ({@code text.Token}): words and punctuation found by LiteraryNLP's own
 *       segmenter;</li>
 *   <li><b>Model subwords</b> ({@link org.dynamisengine.literarynlp.burrtoken.ModelSubword}): a language model's
 *       tokens, which follow no linguistic boundary and may even split a character.</li>
 * </ul>
 *
 * <p>Counts come only from tokenizer families for which BurrToken reproduced reference token ids exactly
 * ({@link org.dynamisengine.literarynlp.burrtoken.TokenizerFamilies}); every other family is refused as needing a
 * native tokenizer, and no count is ever estimated from words or characters.
 */
package org.dynamisengine.literarynlp.burrtoken;
