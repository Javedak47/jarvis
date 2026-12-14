package com.jarvis.assistant.ai
import org.junit.Assert.assertEquals
import org.junit.Test
class RoutingFailureMessageTest {
 @Test fun missingProfile() = assertEquals("कोई AI मॉडल Save नहीं किया गया है—Models में जाकर Save दबाएं।", routingFailureMessage(false,false,true,false,false))
 @Test fun unvalidatedInternet() = assertEquals("इंटरनेट उपलब्ध नहीं है (Unvalidated Network), इसलिए Cloud AI काम नहीं कर सकता।", routingFailureMessage(true,false,false,false,false))
 @Test fun missingKey() = assertEquals("Saved API Key पढ़ी नहीं जा सकी—कृपया Models में जाकर API Key दोबारा Save करें।", routingFailureMessage(true,true,true,false,false))
 @Test fun offlineDoesNotSuggestCloud() = assertEquals("इस मोड में कोई उपलब्ध AI मॉडल नहीं है। Models और AI Mode की सेटिंग जाँचें।", routingFailureMessage(true,false,false,false,true))
}