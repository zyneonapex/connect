/**
 * Shared protocol of Apex Connect.
 * <p>
 * Contains every data type that both the Apex Connect server and its clients (initially the NEX
 * App) need to know: REST requests and responses, the WebSocket envelope, event types, error codes
 * and known resource types. This module does not depend on Spring.
 * <p>
 * Changes to this package are additive. Incompatible changes increase
 * {@link com.zyneonstudios.apex.connect.protocol.ApexProtocol#VERSION}.
 */
package com.zyneonstudios.apex.connect.protocol;
