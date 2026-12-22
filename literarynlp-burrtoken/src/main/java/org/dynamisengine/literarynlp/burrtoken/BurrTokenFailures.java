package org.dynamisengine.literarynlp.burrtoken;

import org.dynamisengine.burrtoken.TokenizerFailure;

/** Turns BurrToken's failures into short, stable descriptions. BurrToken's messages carry no input text. */
final class BurrTokenFailures {
    private BurrTokenFailures() {
    }

    /** Code, place and message of a BurrToken failure, or the exception's class and message otherwise. */
    static String describe(RuntimeException e) {
        if (e instanceof TokenizerFailure failure) {
            String place = failure.unit() == TokenizerFailure.Unit.NONE ? ""
                    : " at " + failure.unit() + " " + failure.position();
            return failure.code() + place + ": " + e.getMessage();
        }
        return e.getClass().getSimpleName() + ": " + e.getMessage();
    }

    /** The BurrToken failure code, or {@code null} when the exception is not a BurrToken failure. */
    static TokenizerFailure.Code code(RuntimeException e) {
        return e instanceof TokenizerFailure failure ? failure.code() : null;
    }
}
