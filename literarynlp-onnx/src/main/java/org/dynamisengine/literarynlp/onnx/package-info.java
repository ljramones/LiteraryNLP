/**
 * Optional learned component: sentence embeddings on ONNX Runtime and a passage finder built on them.
 *
 * <p>Three kinds of position stay distinct here. <em>Document offsets</em> are core
 * {@code Citation}s: UTF-16 spans of a paragraph, verifiable against the book. <em>Linguistic
 * tokens</em> are the core {@code text.Token}s the rule-based analyses use. <em>Model subwords</em>
 * ({@link org.dynamisengine.literarynlp.onnx.Subword}) are WordPiece vocabulary entries the network
 * sees; each keeps the span of the text it came from, and
 * {@link org.dynamisengine.literarynlp.onnx.Encoding#citeSubword} turns that span into a citation.
 *
 * <ul>
 *   <li>{@link org.dynamisengine.literarynlp.onnx.WordPieceTokenizer}: BERT uncased WordPiece with
 *       exact Hugging Face {@code tokenizers} parity (ids and offsets).</li>
 *   <li>{@link org.dynamisengine.literarynlp.onnx.MiniLmEmbedder}: all-MiniLM-L6-v2 from a local ONNX
 *       export, mean pooled and normalised.</li>
 *   <li>{@link org.dynamisengine.literarynlp.onnx.PassageFinder}: ranks passages against an author's
 *       paraphrase and returns {@link org.dynamisengine.literarynlp.onnx.PassageCandidate}s, which
 *       always require confirmation.</li>
 * </ul>
 *
 * <p>Nothing in the core depends on this package. No model weights are bundled: the model
 * directory is supplied at runtime.
 */
package org.dynamisengine.literarynlp.onnx;
