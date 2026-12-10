Feature: Internal failures log the full exception class
  When an internal catch site logs a failure, the event carries the
  fully qualified exception class in :ex-class, so a throwable with a nil
  message still says what failed. The event does not carry the raw
  exception message under :error-message. (Public log/ex is unchanged and is
  covered by specs, not here.)

  Background:
    Given an Isaac root at "target/test-state"

  @wip
  Scenario: a component whose stop throws with no message logs its class
    Given the widget test component module is registered
    And the widget component throws a message-less IllegalStateException when it stops
    And config:
      | key               | value |
      | server.auth.token | test  |
    When the Isaac runner is started
    And the Isaac runner is stopped
    Then the log has entries matching:
      | level  | event                  | component | ex-class                      | error-message |
      | :error | :component/stop-failed | widget    | java.lang.IllegalStateException |               |

  @wip
  Scenario: a module whose activation throws with no message logs its class
    Given a module whose activation throws a message-less IllegalStateException
    And config:
      | key               | value |
      | server.auth.token | test  |
    When the config is loaded
    Then the log has entries matching:
      | level  | event                      | ex-class                      | error-message |
      | :error | :module/activation-failed  | java.lang.IllegalStateException |               |
