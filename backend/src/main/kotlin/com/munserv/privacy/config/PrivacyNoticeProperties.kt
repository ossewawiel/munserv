package com.munserv.privacy.config

import org.springframework.boot.context.properties.ConfigurationProperties

/**
 * Where the privacy notice files are, as a Spring resource location (`classpath:` or `file:`).
 *
 * A pod sets its own folder through `PRIVACY_NOTICE_LOCATION`; it holds `version.txt`,
 * `en.txt`, `af.txt` and `zu.txt`. The default is the placeholder that ships with MunServ.
 */
@ConfigurationProperties(prefix = "munserv.privacy-notice")
data class PrivacyNoticeProperties(
    val location: String = "classpath:/privacy-notice/",
)
