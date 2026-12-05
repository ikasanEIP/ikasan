/*
 * Shows an event payload. JSON and XML are indented for reading; the user can switch to the payload as stored.
 * The payload is always shown as text, never as markup.
 */
import { h } from './dom.js';

function prettyJson(text) {
    const trimmed = text.trim();
    if (!trimmed.startsWith('{') && !trimmed.startsWith('[')) {
        return null;
    }
    try {
        return JSON.stringify(JSON.parse(trimmed), null, 2);
    } catch (ignored) {
        return null;
    }
}

function escapeText(text) {
    return text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
}

function escapeAttribute(text) {
    return escapeText(text).replace(/"/g, '&quot;');
}

function xmlNode(node, depth, lines) {
    const indent = '  '.repeat(depth);
    switch (node.nodeType) {
        case Node.ELEMENT_NODE: {
            const attributes = [...node.attributes].map((a) => ` ${a.name}="${escapeAttribute(a.value)}"`).join('');
            const children = [...node.childNodes].filter((child) =>
                child.nodeType !== Node.TEXT_NODE || child.nodeValue.trim() !== '');
            if (children.length === 0) {
                lines.push(`${indent}<${node.nodeName}${attributes}/>`);
            } else if (children.length === 1 && children[0].nodeType === Node.TEXT_NODE) {
                lines.push(`${indent}<${node.nodeName}${attributes}>${escapeText(children[0].nodeValue.trim())}</${node.nodeName}>`);
            } else {
                lines.push(`${indent}<${node.nodeName}${attributes}>`);
                children.forEach((child) => xmlNode(child, depth + 1, lines));
                lines.push(`${indent}</${node.nodeName}>`);
            }
            break;
        }
        case Node.TEXT_NODE:
            lines.push(indent + escapeText(node.nodeValue.trim()));
            break;
        case Node.CDATA_SECTION_NODE:
            lines.push(`${indent}<![CDATA[${node.nodeValue}]]>`);
            break;
        case Node.COMMENT_NODE:
            lines.push(`${indent}<!--${node.nodeValue}-->`);
            break;
        case Node.PROCESSING_INSTRUCTION_NODE:
            lines.push(`${indent}<?${node.target} ${node.data}?>`);
            break;
        default:
            break;
    }
}

function prettyXml(text) {
    const trimmed = text.trim();
    if (!trimmed.startsWith('<')) {
        return null;
    }
    const parsed = new DOMParser().parseFromString(trimmed, 'application/xml');
    if (parsed.getElementsByTagName('parsererror').length > 0) {
        return null;
    }
    const lines = [];
    [...parsed.childNodes].forEach((node) => xmlNode(node, 0, lines));
    return lines.join('\n');
}

/** The format the payload was recognised as and its indented form, or null when it is neither JSON nor XML. */
export function pretty(text) {
    if (typeof text !== 'string' || text === '') {
        return null;
    }
    const json = prettyJson(text);
    if (json !== null) {
        return { format: 'JSON', text: json };
    }
    const xml = prettyXml(text);
    return xml !== null ? { format: 'XML', text: xml } : null;
}

/** The payload in a scrolling box, indented when it is JSON or XML, with a button to show it as stored. */
export function payloadView(text) {
    const stored = text === null || text === undefined ? '' : String(text);
    const indented = pretty(stored);
    const content = h('pre', { class: 'payload', id: 'payload', tabindex: '0' }, indented ? indented.text : stored);
    if (!indented) {
        return h('div', {}, content);
    }
    let showingIndented = true;
    const toggle = h('button', {
        type: 'button',
        class: 'btn btn-sm btn-outline-secondary',
        'aria-pressed': 'false',
        onclick: () => {
            showingIndented = !showingIndented;
            content.textContent = showingIndented ? indented.text : stored;
            toggle.textContent = showingIndented ? 'Show as stored' : `Show indented ${indented.format}`;
            toggle.setAttribute('aria-pressed', String(!showingIndented));
        }
    }, 'Show as stored');
    return h('div', {},
        h('div', { class: 'actions d-flex align-items-center gap-2 mb-2' },
            h('span', { class: 'note text-body-secondary small' }, `${indented.format}, indented for reading.`), toggle),
        content);
}
