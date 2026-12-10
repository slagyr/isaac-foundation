(ns isaac.foundation.component.failure-logging-steps
  (:require
    [gherclj.core :as g :refer [defgiven helper!]]
    [isaac.foundation.component.fixture.widget :as widget]
    [isaac.foundation.module.discovery :as discovery]))

(helper! isaac.foundation.component.failure-logging-steps)

(defn widget-stop-throws []
  (widget/fail-on-stop!))

(defn fail-activation! [_entry]
  (throw (IllegalStateException.)))

(defn module-activation-throws []
  (let [foundation (discovery/foundation-index)
        berth-id   :isaac.foundation.failure-logging/entry]
    (g/assoc! :foundation-index-override
              (assoc foundation :marigold.failure-logging
                     {:coord {}
                      :manifest {:id :marigold.failure-logging
                                 :berths {berth-id {:description "Failure logging fixture"
                                                    :schema {:type :seq
                                                             :spec {:type :map
                                                                    :factory 'isaac.foundation.component.failure-logging-steps/fail-activation!}}}}
                                 berth-id [{:name "broken"}]}
                      :path nil}))))

(defgiven "the widget component throws a message-less IllegalStateException when it stops"
  isaac.foundation.component.failure-logging-steps/widget-stop-throws)

(defgiven "a module whose activation throws a message-less IllegalStateException"
  isaac.foundation.component.failure-logging-steps/module-activation-throws)
