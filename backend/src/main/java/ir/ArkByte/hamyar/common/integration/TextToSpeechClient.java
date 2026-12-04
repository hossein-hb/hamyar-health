package ir.ArkByte.hamyar.common.integration;

/** Port of the text-to-speech provider behind {@code POST /voice-assistant/speech}. */
public interface TextToSpeechClient {

    /** Synthesises the text and returns WAV bytes. */
    byte[] synthesize(String text);
}
