package app.callback.lights.people;

import static org.junit.Assert.*;

import app.callback.lights.AddressBook;
import app.callback.lights.TestPhone;
import app.callback.lights.rules.RuleStore;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {26, 34})
public class ContactsTest {
  @org.junit.Rule public final TestPhone phone = new TestPhone();

  // ---- the app's classes, in one place ----

  private ContactBook contacts() { return new ContactBook(phone.context()); }
  private String names() { return String.join(", ", contacts().names()); }
  private String rule(String what, String number) { return contacts().ruleForNumber(what, number); }
  private String linked(String pkg, String name) { return contacts().ruleForSameNumber(pkg, name); }
  private boolean allowed() { return contacts().isAllowed(); }
  private void person(String key, String name) { new RuleStore(phone.context()).savePerson(key, name); }
  private static boolean matches(String name, String typed) { return ContactMatch.nameMatches(name, typed); }
  /** The same whichever comes first. */
  private static boolean same(String a, String b) {
    boolean one = ContactMatch.sameNumber(a, b);
    assertEquals(one, ContactMatch.sameNumber(b, a));
    return one;
  }

  // ---- numbers ----

  @Test public void sameNumber() {
    assertTrue(same("060 123 4567", "+381 60 123 4567"));
    assertTrue(same("060/123-4567", "0601234567"));
    assertTrue(same("00381601234567", "+381601234567"));
    assertTrue("short ones only as they are", same("112", "112"));
    assertTrue(same("0112", "112"));
    assertTrue("seven digits are enough", same("1234567", "+3811234567"));
  }

  @Test public void anotherNumber() {
    assertFalse(same("0601234567", "0601234568"));
    assertFalse("six digits are not enough", same("234567", "1234567"));
    assertFalse(same("112", "9112"));
    assertFalse("the end counts, not the start", same("1234567", "12345678"));
    assertFalse(same("", ""));
    assertFalse(same("private", "unknown"));
    assertFalse(same("000", "0"));
    assertFalse(same("", "1234567"));
  }

  // ---- names ----

  @Test public void matchesTheStartOfAnyWord() {
    assertTrue(matches("Ann Lee", "a"));
    assertTrue(matches("Ann Lee", "lee"));
    assertTrue(matches("Ann Lee", "ann l"));
    assertTrue(matches("Ann-Lee", "lee"));
    assertTrue(matches("(Lee) 2nd", "2"));
    assertFalse(matches("Ann Lee", "nn"));
    assertFalse(matches("Ann Lee", "lee a"));
    assertFalse(matches("Ann2", "2"));
    assertFalse(matches("Ann", "anna"));
  }

  @Test public void matchesWithoutAccents() {
    assertTrue(matches("Čedomir", "ce"));
    assertTrue(matches("Đorđe", "dord"));
    assertTrue(matches("Øyvind Łukasz", "oy"));
    assertTrue(matches("Øyvind Łukasz", "lu"));
    assertTrue(matches("İpek", "ip"));
    assertFalse("what is typed has none", matches("Čedomir", "č"));
    assertFalse("and is in small letters", matches("Ann", "A"));
  }

  @Test public void spacesAroundWhatIsTypedDoNotMatter() {
    assertTrue(matches("Ann Lee", " ann "));
    assertTrue("nothing typed is anyone", matches("Ann", " "));
    assertFalse("but not someone without a name", matches("", ""));
  }

  @Test public void listsEachNameOnceInOrder() {
    AddressBook.install().add("Zoe", "1").add("ćira", "2").add("Bea", "3").add(" Bea ", "4").add("anna", "5")
      .add("Dan", null).add(null, "6").add("  ", "7").add("Čeda", "8");
    assertEquals("anna, Bea, Čeda, ćira, Dan, Zoe", names());
  }

  @Test public void withoutPermissionThereIsNobody() {
    AddressBook.install().add("Ann", "0601234567");
    person("@call/Ann", "Ann");
    assertTrue(allowed());
    assertEquals("@call/Ann", rule("@call", "0601234567"));
    AddressBook.forbid();
    assertFalse(allowed());
    assertEquals("", names());
    assertNull(rule("@call", "0601234567"));
    assertNull(linked("@call", "Ann"));
  }

  @Test public void contactsThatCannotBeRead() {
    AddressBook book = AddressBook.install().add("Ann", "0601234567");
    person("a/Ann", "Ann");
    book.breakDown();
    assertEquals("", names());
    assertNull(rule("a", "0601234567"));
    assertNull(linked("a", "Ann"));
  }

  // ---- the rule of whoever calls ----

  @Test public void findsTheRuleByNumber() {
    AddressBook.install().add("Ann", "060 123 4567").add("Work", "060 123 4567").add("Bea", "060 765 4321")
      .add("Dan", null);
    person("@call/Work", "Work");
    person("@sms/Bea", "Bea");
    assertEquals("any name with this number", "@call/Work", rule("@call", "+381601234567"));
    assertNull("no rule for calls", rule("@call", "0607654321"));
    assertEquals("@sms/Bea", rule("@sms", "0607654321"));
    assertNull(rule("@missed", "0607654321"));
    assertNull(rule("@call", "0600000000"));
    assertNull(rule("@call", ""));
    assertNull(rule("@call", "private"));
  }

  @Test public void theFirstNameGoesFirst() {
    AddressBook.install().add("Work", "0601234567").add("Ann", "0601234567");
    person("@call/Work", "Work");
    person("@call/Ann", "Ann");
    assertEquals("@call/Ann", rule("@call", "0601234567"));
  }

  // ---- one person under two names ----

  @Test public void findsTheRuleUnderAnotherName() {
    AddressBook.install().add("Mum", "060 123 4567").add("Ann Lee", "+381 60 123 4567").add("Bea", "060 765 4321");
    person("a/Mum", "Mum");
    assertEquals("a/Mum", linked("a", "Ann Lee"));
    assertEquals("a/Mum", linked("a", "Mum"));
    assertNull(linked("a", "Bea"));
    assertNull(linked("a", "Nobody"));
    assertNull("another app", linked("b", "Ann Lee"));
  }

  @Test public void findsTheNameInTheMessenger() {
    AddressBook.install().add("Mum", " annie ", "0601234567").add("Bea", "Bea", "0607654321").add("Dan", "annie",
      null);
    person("a/Mum", "Mum");
    person("a/x", "Bea");
    assertEquals("the messenger's name for her", "a/Mum", linked("a", "annie"));
    assertEquals("a/x", linked("a", "Bea"));
  }

  @Test public void theRuleMayHaveTheNameInTheMessenger() {
    AddressBook.install().add("Mum", "annie", "0601234567");
    person("a/7", "annie");
    assertEquals("a/7", linked("a", "Mum"));
  }

  @Test public void someoneWithoutANumberIsNotLinked() {
    AddressBook.install().add("Ann", null).add("Bea", "private");
    person("a/Ann", "Ann");
    person("a/Bea", "Bea");
    assertNull(linked("a", "Ann"));
    assertNull(linked("a", "Bea"));
  }
}
