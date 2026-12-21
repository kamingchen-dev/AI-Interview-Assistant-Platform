package interview.guide.modules.voiceinterview.service;

/** The voice interview player uses 24 kHz, 16 bits, small-end monophone PCM. */
public interface InterviewSpeechSynthesizer {
  byte[] synthesize(String text);
}
