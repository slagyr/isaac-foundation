(ns isaac.foundation.public-exception-shape-spec
  (:require
    [isaac.foundation.logger :as log]
    [isaac.foundation.spec-helper :as helper]
    [speclj.core :refer [describe it should=]]))

(describe "public exception logging"
  (helper/with-captured-logs)

  (it "keeps the simple class name and raw message for existing consumers"
    (log/ex :test/public-exception (java.net.ConnectException. "refused") :module "m")
    (let [entry (first @log/captured-logs)]
      (should= "ConnectException" (:ex-class entry))
      (should= true (contains? entry :error-message))
      (should= "refused" (:error-message entry))
      (should= "m" (:module entry)))))
