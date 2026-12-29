package tc.oc.pgm.util.skin;

/** A self-contained skin */
public record Skin(String data, String signature) {
  public static final Skin EMPTY = new Skin(null, null);

  /**
   * Return the base64 encoded data for this skin, or null if this is the empty skin i.e. Steve/Alex
   */
  public String getData() {
    return data;
  }

  /** Return the base64 encoded signature for this skin, or null if this skin has no signature */
  public String getSignature() {
    return signature;
  }

  /** Return true if this is the empty skin i.e. Steve/Alex */
  public boolean isEmpty() {
    return this.data == null;
  }
}
