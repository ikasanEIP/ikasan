/* 
 * $Id$
 * $URL$
 *
 * ====================================================================
 * Ikasan Enterprise Integration Platform
 * 
 * Distributed under the Modified BSD License.
 * Copyright notice: The copyright for this software and a full listing 
 * of individual contributors are as shown in the packaged copyright.txt 
 * file. 
 * 
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without 
 * modification, are permitted provided that the following conditions are met:
 *
 *  - Redistributions of source code must retain the above copyright notice, 
 *    this list of conditions and the following disclaimer.
 *
 *  - Redistributions in binary form must reproduce the above copyright notice, 
 *    this list of conditions and the following disclaimer in the documentation 
 *    and/or other materials provided with the distribution.
 *
 *  - Neither the name of the ORGANIZATION nor the names of its contributors may
 *    be used to endorse or promote products derived from this software without 
 *    specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" 
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE 
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE 
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE 
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL 
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR 
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER 
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE 
 * USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 * ====================================================================
 */
package org.ikasan.serialiser.service;

import com.esotericsoftware.kryo.Serializer;
import jakarta.jms.JMSException;
import jakarta.jms.MapMessage;
import jakarta.jms.TextMessage;
import org.ikasan.serialiser.converter.JmsMapMessageConverter;
import org.ikasan.serialiser.converter.JmsTextMessageConverter;
import org.ikasan.serialiser.model.JmsMapMessageDefaultImpl;
import org.ikasan.serialiser.model.JmsTextMessageDefaultImpl;
import org.ikasan.serialiser.model.JobExecutionContextDefaultImpl;
import org.ikasan.spec.serialiser.Converter;
import org.ikasan.spec.serialiser.Serialiser;
import org.ikasan.spec.serialiser.SerialiserFactory;
import org.junit.Assert;
import org.junit.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;

/**
 * Test class for SerialiserFactoryKryoImpl.
 * 
 * @author Ikasan Development Team
 */
public class GenericKryoToBytesSerialiserTest
{
    /** one serialiser service should provide all serialiser instances */

    /**
     * Test
     */
    @Test
    public void test_getSerialiser_for_string_successful()
    {
    	HashMap<Class,Serializer> serialisers = new HashMap<Class,Serializer>();
    	serialisers.put(File.class, new FileKryoSerialiser());
    	HashMap<Class,Converter> converters = new HashMap<Class,Converter>();
    	converters.put(TextMessage.class, new JmsTextMessageConverter());
    	converters.put(MapMessage.class, new JmsMapMessageConverter());
    	
    	SerialiserFactory serialiserFactory = new SerialiserFactoryKryoImpl(serialisers, converters);
    	
        // object for serialise/deserialise test
        String str = new String("test");

        // get a serialiser
        Serialiser<String,byte[]> serialiser = serialiserFactory.getDefaultSerialiser();

        // serialise it
        byte[] bytes = serialiser.serialise(str);

        // deserialise it
        String restored = serialiser.deserialise(bytes);
        Assert.assertTrue(restored.equals(str));
    }

    /**
     * Test
     */
    @Test
    public void test_getSerialiser_for_integer_successful()
    {
    	HashMap<Class,Serializer> serialisers = new HashMap<Class,Serializer>();
    	serialisers.put(File.class, new FileKryoSerialiser());
    	HashMap<Class,Converter> converters = new HashMap<Class,Converter>();
    	converters.put(TextMessage.class, new JmsTextMessageConverter());
    	converters.put(MapMessage.class, new JmsMapMessageConverter());
    	
    	SerialiserFactory serialiserFactory = new SerialiserFactoryKryoImpl(serialisers, converters);    	
        // object for serialise/deserialise test
        Integer myInt = Integer.valueOf(10);

        // get a serialiser
        Serialiser<Integer,byte[]> serialiser = serialiserFactory.getDefaultSerialiser();

        // serialise it
        byte[] bytes = serialiser.serialise(myInt);

        // deserialise it
        Integer restored = serialiser.deserialise(bytes);
        Assert.assertTrue(restored.equals(myInt));
    }

    /**
     * Test
     */
    @Test
    public void test_getSerialiser_for_primitiveClass_successful()
    {
    	HashMap<Class,Serializer> serialisers = new HashMap<Class,Serializer>();
    	serialisers.put(File.class, new FileKryoSerialiser());
    	HashMap<Class,Converter> converters = new HashMap<Class,Converter>();
    	converters.put(TextMessage.class, new JmsTextMessageConverter());
    	converters.put(MapMessage.class, new JmsMapMessageConverter());
    	
    	SerialiserFactory serialiserFactory = new SerialiserFactoryKryoImpl(serialisers, converters);
    	
        // object for serialise/deserialise test
        PrimitiveClass primitiveClass = new PrimitiveClass();

        // get a serialiser
        Serialiser<PrimitiveClass,byte[]> serialiser = serialiserFactory.getDefaultSerialiser();

        // serialise it
        byte[] bytes = serialiser.serialise(primitiveClass);

        // deserialise it
        PrimitiveClass restored = serialiser.deserialise(bytes);
        Assert.assertTrue(restored.equals(primitiveClass));
    }
    
    /**
     * Test
     * @throws JMSException 
     */
    @Test
    public void test_getSerialiser_for_textMessage_successful() throws JMSException
    {
    	HashMap<Class,Serializer> serialisers = new HashMap<Class,Serializer>();
    	serialisers.put(File.class, new FileKryoSerialiser());
    	HashMap<Class,Converter> converters = new HashMap<Class,Converter>();
    	converters.put(TextMessage.class, new JmsTextMessageConverter());
    	converters.put(MapMessage.class, new JmsMapMessageConverter());

    	SerialiserFactory serialiserFactory = new SerialiserFactoryKryoImpl(serialisers, converters);
    	
        // object for serialise/deserialise test
        JmsTextMessageDefaultImpl message = new JmsTextMessageDefaultImpl();
        message.setText("This is some text");

        // get a serialiser
        Serialiser<JmsTextMessageDefaultImpl,byte[]> serialiser = serialiserFactory.getDefaultSerialiser();

        // serialise it
        byte[] bytes = serialiser.serialise(message);

        // deserialise it
        JmsTextMessageDefaultImpl restored = serialiser.deserialise(bytes);
        Assert.assertTrue(restored.equals(message));
    }
    
    /**
     * Test
     * @throws JMSException 
     */
    @Test
    public void test_getSerialiser_for_mapMessage_successful() throws JMSException
    {
    	HashMap<Class,Serializer> serialisers = new HashMap<Class,Serializer>();
    	serialisers.put(File.class, new FileKryoSerialiser());
    	HashMap<Class,Converter> converters = new HashMap<Class,Converter>();
    	converters.put(TextMessage.class, new JmsTextMessageConverter());
    	converters.put(MapMessage.class, new JmsMapMessageConverter());
    	
    	SerialiserFactory serialiserFactory = new SerialiserFactoryKryoImpl(serialisers, converters);
    	
        // object for serialise/deserialise test
        JmsMapMessageDefaultImpl message = new JmsMapMessageDefaultImpl();
        message.setString("testString1", "string 1");
        message.setString("testString1", "string 1");
        message.setBoolean("Boolean1", true);
        message.setBoolean("Boolean2", false);

        // get a serialiser
        Serialiser<JmsMapMessageDefaultImpl,byte[]> serialiser = serialiserFactory.getDefaultSerialiser();

        // serialise it
        byte[] bytes = serialiser.serialise(message);

        // deserialise it
        JmsMapMessageDefaultImpl restored = serialiser.deserialise(bytes);
        Assert.assertTrue(restored.equals(message));
    }
    
    /**
     * Test
     * @throws JMSException 
     */
    @Test
    public void test_getSerialiser_for_jobContextMessage_successful() throws JMSException
    {
    	HashMap<Class,Serializer> serialisers = new HashMap<Class,Serializer>();
    	serialisers.put(File.class, new FileKryoSerialiser());
    	HashMap<Class,Converter> converters = new HashMap<Class,Converter>();
    	converters.put(TextMessage.class, new JmsTextMessageConverter());
    	converters.put(MapMessage.class, new JmsMapMessageConverter());
    	
    	SerialiserFactory serialiserFactory = new SerialiserFactoryKryoImpl(serialisers, converters);
    	
        // object for serialise/deserialise test
    	JobExecutionContextDefaultImpl message = new JobExecutionContextDefaultImpl();
        

        // get a serialiser
        Serialiser<JobExecutionContextDefaultImpl,byte[]> serialiser = serialiserFactory.getDefaultSerialiser();

        // serialise it
        byte[] bytes = serialiser.serialise(message);

        // deserialise it
        JobExecutionContextDefaultImpl restored = serialiser.deserialise(bytes);
        Assert.assertTrue(restored.equals(message));
    }
    
    /**
     * Test
     * @throws JMSException 
     */
    @Test
    public void test_getSerialiser_for_hashmap_successful() throws JMSException
    {
    	HashMap<Class,Serializer> serialisers = new HashMap<Class,Serializer>();
    	serialisers.put(File.class, new FileKryoSerialiser());
    	HashMap<Class,Converter> converters = new HashMap<Class,Converter>();
    	converters.put(TextMessage.class, new JmsTextMessageConverter());
    	converters.put(MapMessage.class, new JmsMapMessageConverter());

    	SerialiserFactory serialiserFactory = new SerialiserFactoryKryoImpl(serialisers, converters);
    	
        // object for serialise/deserialise test
    	HashMap<String, Object> hashMap = new HashMap<String, Object>();
    	hashMap.put("string 1", Integer.valueOf(1));
    	hashMap.put("string 2", Long.valueOf(1));
    	hashMap.put("string 3", new String("1"));
    	hashMap.put("string 4", Integer.valueOf(1));
    	hashMap.put("string 5", Character.valueOf('1'));

        // get a serialiser
        Serialiser<HashMap<String, Object>,byte[]> serialiser = serialiserFactory.getDefaultSerialiser();

        // serialise it
        byte[] bytes = serialiser.serialise(hashMap);

        // deserialise it
        HashMap<String, Object> restored = serialiser.deserialise(bytes);
        Assert.assertTrue(restored.equals(hashMap));
    }
    
    /**
     * Test
     * @throws JMSException 
     */
    @Test
    public void test_getSerialiser_for_arraylist_successful() throws JMSException
    {
    	HashMap<Class,Serializer> serialisers = new HashMap<Class,Serializer>();
    	serialisers.put(File.class, new FileKryoSerialiser());
    	HashMap<Class,Converter> converters = new HashMap<Class,Converter>();
    	converters.put(TextMessage.class, new JmsTextMessageConverter());
    	converters.put(MapMessage.class, new JmsMapMessageConverter());

    	SerialiserFactory serialiserFactory = new SerialiserFactoryKryoImpl(serialisers, converters);
    	
        // object for serialise/deserialise test
    	ArrayList<Object> arrayList = new ArrayList<Object>();
    	arrayList.add(Integer.valueOf(1));
    	arrayList.add(Long.valueOf(1));
    	arrayList.add(new String("1"));
    	arrayList.add(Integer.valueOf(1));
    	arrayList.add(Character.valueOf('1'));
    	arrayList.add(new Date());

        // get a serialiser
        Serialiser<ArrayList<Object>,byte[]> serialiser = serialiserFactory.getDefaultSerialiser();

        // serialise it
        byte[] bytes = serialiser.serialise(arrayList);

        // deserialise it
        ArrayList<Object> restored = serialiser.deserialise(bytes);
        Assert.assertTrue(restored.equals(arrayList));
    }
    
    /**
     * Test
     * @throws JMSException 
     */
    @Test
    public void test_getSerialiser_for_array_successful() throws JMSException
    {
    	HashMap<Class,Serializer> serialisers = new HashMap<Class,Serializer>();
    	serialisers.put(File.class, new FileKryoSerialiser());
    	HashMap<Class,Converter> converters = new HashMap<Class,Converter>();
    	converters.put(TextMessage.class, new JmsTextMessageConverter());
    	converters.put(MapMessage.class, new JmsMapMessageConverter());

    	SerialiserFactory serialiserFactory = new SerialiserFactoryKryoImpl(serialisers, converters);
    	
        // object for serialise/deserialise test
    	Object[] array = new Object[6];
    	array[0] = Integer.valueOf(1);
    	array[1] = (Long.valueOf(1));
    	array[2] = (new String("1"));
    	array[3] = (Integer.valueOf(1));
    	array[4] = (Character.valueOf('1'));
    	array[5] = (new Date());

        // get a serialiser
        Serialiser<Object[] ,byte[]> serialiser = serialiserFactory.getDefaultSerialiser();

        // serialise it
        byte[] bytes = serialiser.serialise(array);

        // deserialise it
        Object[] restored = serialiser.deserialise(bytes);
        Assert.assertTrue(restored[0].equals(array[0]));
        Assert.assertTrue(restored[1].equals(array[1]));
        Assert.assertTrue(restored[2].equals(array[2]));
        Assert.assertTrue(restored[3].equals(array[3]));
        Assert.assertTrue(restored[4].equals(array[4]));
        Assert.assertTrue(restored[5].equals(array[5]));
    }

    /**
     * Test serialise within a limit returns the same bytes as serialise when the object fits.
     */
    @Test
    public void test_serialise_within_limit_when_object_fits()
    {
        GenericKryoToBytesSerialiser<Object> serialiser = (GenericKryoToBytesSerialiser<Object>) new SerialiserFactoryKryoImpl().getDefaultSerialiser();
        String source = "a string that fits";

        byte[] unlimited = serialiser.serialise(source);
        byte[] limited = serialiser.serialise(source, unlimited.length);

        Assert.assertArrayEquals(unlimited, limited);
        Assert.assertEquals(source, serialiser.deserialise(limited));
    }

    /**
     * Test serialise within a limit returns null when the object is one byte too large.
     */
    @Test
    public void test_serialise_within_limit_when_object_is_too_large()
    {
        GenericKryoToBytesSerialiser<Object> serialiser = (GenericKryoToBytesSerialiser<Object>) new SerialiserFactoryKryoImpl().getDefaultSerialiser();
        byte[] source = new byte[100000];

        int size = serialiser.serialise(source).length;

        Assert.assertNotNull(serialiser.serialise(source, size));
        Assert.assertNull(serialiser.serialise(source, size - 1));
        Assert.assertNull(serialiser.serialise(source, 10));
    }

    /**
     * Test the limit applies to fields of an object, where Kryo wraps exceptions.
     */
    @Test
    public void test_serialise_within_limit_for_object_with_large_field()
    {
        GenericKryoToBytesSerialiser<Object> serialiser = (GenericKryoToBytesSerialiser<Object>) new SerialiserFactoryKryoImpl().getDefaultSerialiser();
        ArrayList<Object> source = new ArrayList<>();
        source.add("small");
        source.add(new byte[100000]);

        Assert.assertNull(serialiser.serialise(source, 1000));
        Assert.assertNotNull(serialiser.serialise(source, 200000));
    }

    /**
     * Test converters still apply when serialising within a limit.
     */
    @Test
    public void test_serialise_within_limit_applies_converters() throws JMSException
    {
        HashMap<Class, Converter> converters = new HashMap<>();
        converters.put(TextMessage.class, new JmsTextMessageConverter());
        GenericKryoToBytesSerialiser<Object> serialiser = (GenericKryoToBytesSerialiser<Object>)
            new SerialiserFactoryKryoImpl(new HashMap<Class, Serializer>(), converters).getDefaultSerialiser();
        TextMessage message = new org.apache.activemq.command.ActiveMQTextMessage();
        message.setText("text");

        Object restored = serialiser.deserialise(serialiser.serialise(message, 10000));

        Assert.assertTrue(restored instanceof JmsTextMessageDefaultImpl);
    }

    /**
     * Test a limit of zero or less is refused.
     */
    @Test(expected = IllegalArgumentException.class)
    public void test_serialise_within_limit_refuses_zero()
    {
        ((GenericKryoToBytesSerialiser<Object>) new SerialiserFactoryKryoImpl().getDefaultSerialiser()).serialise("x", 0);
    }
}
