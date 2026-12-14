/** Cross-cutting code every module may use. It is OPEN and must never depend on a business module. */
@ApplicationModule(type = ApplicationModule.Type.OPEN)
package com.healthvision.shared;

import org.springframework.modulith.ApplicationModule;
