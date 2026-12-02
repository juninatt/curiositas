package se.pbt.historyrefinery.person;

/**
 * What kind of alternative name a person had, so that for example a regnal name can be told apart
 * from a nickname.
 */
public enum NameType {
    NICKNAME,
    PEN_NAME,
    REGNAL_NAME,
    BIRTH_NAME,
    SPELLING_VARIANT
}
